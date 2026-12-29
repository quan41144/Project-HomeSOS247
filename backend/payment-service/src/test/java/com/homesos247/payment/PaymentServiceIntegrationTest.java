package com.homesos247.payment;

import com.homesos247.payment.domain.enums.PaymentTypes.OrderType;
import com.homesos247.payment.domain.enums.PaymentTypes.PaymentMethod;
import com.homesos247.payment.domain.enums.PaymentTypes.PaymentPurpose;
import com.homesos247.payment.domain.enums.PaymentTypes.RefundReason;
import com.homesos247.payment.dto.PaymentDtos.AdminCreditRequest;
import com.homesos247.payment.dto.PaymentDtos.ChargeRequest;
import com.homesos247.payment.dto.PaymentDtos.ChargeResponse;
import com.homesos247.payment.dto.PaymentDtos.RefundRequest;
import com.homesos247.payment.dto.PaymentDtos.RefundResponse;
import com.homesos247.payment.exception.PaymentException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PaymentServiceIntegrationTest extends PaymentIntegrationTestBase {

    @Test
    void concurrentChargesNeverOverdrawWallet() throws Exception {
        UUID userId = UUID.randomUUID();
        creditDemo(userId, 10_000, "credit-" + userId);
        assertEquals(10_000, walletBalance(userId, "demo_balance"));

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<ChargeResponse>> futures = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                int idx = i;
                futures.add(pool.submit(() -> {
                    start.await(5, TimeUnit.SECONDS);
                    ChargeRequest req = new ChargeRequest(
                            userId, PaymentPurpose.ORDER_PAYMENT, PaymentMethod.WALLET,
                            8_000L, UUID.randomUUID(), OrderType.PURCHASE_ORDER, null, "concurrency-" + idx);
                    return paymentService.chargeInternal(req, "charge-race-" + userId + "-" + idx).value();
                }));
            }
            start.countDown();

            int success = 0;
            int insufficient = 0;
            for (Future<ChargeResponse> future : futures) {
                try {
                    ChargeResponse response = future.get(15, TimeUnit.SECONDS);
                    assertEquals("COMPLETED", response.status());
                    success++;
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                    if (cause instanceof PaymentException pe && "INSUFFICIENT_BALANCE".equals(pe.getErrorCode())) {
                        insufficient++;
                    } else {
                        throw ex;
                    }
                }
            }
            assertEquals(1, success, "Chỉ đúng 1 luồng được trừ tiền");
            assertEquals(1, insufficient, "Luồng còn lại phải nhận INSUFFICIENT_BALANCE");
        } finally {
            pool.shutdownNow();
        }

        assertEquals(2_000, walletBalance(userId, "demo_balance"));
        assertEquals(0, walletBalance(userId, "real_balance"));
        assertEquals(2, ledgerCount(userId)); // 1 ADMIN_CREDIT + 1 REAL_PAYMENT
        Long payments = jdbcTemplate.queryForObject("select count(*) from payments where user_id = ?", Long.class, userId);
        assertEquals(1L, payments);
    }

    @Test
    void concurrentChargesSpendDemoThenRealAndNeverGoNegative() throws Exception {
        UUID userId = UUID.randomUUID();
        creditDemo(userId, 5_000, "credit-" + userId);
        jdbcTemplate.update("update wallets set real_balance = 25000 where user_id = ?", userId);

        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<ChargeResponse>> futures = new ArrayList<>();
            for (int i = 0; i < 2; i++) {
                int idx = i;
                futures.add(pool.submit(() -> {
                    start.await(5, TimeUnit.SECONDS);
                    ChargeRequest req = new ChargeRequest(
                            userId, PaymentPurpose.ORDER_PAYMENT, PaymentMethod.WALLET,
                            20_000L, UUID.randomUUID(), OrderType.SERVICE_ORDER, null, "mixed-race-" + idx);
                    return paymentService.chargeInternal(req, "charge-mixed-" + userId + "-" + idx).value();
                }));
            }
            start.countDown();

            int success = 0;
            int insufficient = 0;
            ChargeResponse winner = null;
            for (Future<ChargeResponse> future : futures) {
                try {
                    winner = future.get(15, TimeUnit.SECONDS);
                    success++;
                } catch (Exception ex) {
                    Throwable cause = ex.getCause() == null ? ex : ex.getCause();
                    if (cause instanceof PaymentException pe && "INSUFFICIENT_BALANCE".equals(pe.getErrorCode())) {
                        insufficient++;
                    } else {
                        throw ex;
                    }
                }
            }
            assertEquals(1, success);
            assertEquals(1, insufficient);
            assertNotNull(winner);
            assertEquals(2, winner.allocations().size());
            assertTrue(winner.allocations().stream().anyMatch(a -> "DEMO".equals(a.pocket()) && a.amount() == 5_000));
            assertTrue(winner.allocations().stream().anyMatch(a -> "REAL".equals(a.pocket()) && a.amount() == 15_000));
        } finally {
            pool.shutdownNow();
        }

        assertEquals(0, walletBalance(userId, "demo_balance"));
        assertEquals(10_000, walletBalance(userId, "real_balance"));
        assertEquals(3, ledgerCount(userId)); // 1 ADMIN_CREDIT + DEMO_CREDIT + REAL_PAYMENT
    }

    @Test
    void idempotencyKeyReplaysSameResponseAndRejectsDifferentPayload() {
        UUID userId = UUID.randomUUID();
        creditDemo(userId, 100_000, "credit-" + userId);
        UUID orderId = UUID.randomUUID();
        ChargeRequest req = new ChargeRequest(
                userId, PaymentPurpose.ORDER_PAYMENT, PaymentMethod.WALLET,
                8_000L, orderId, OrderType.PURCHASE_ORDER, null, "idem");

        var first = paymentService.chargeInternal(req, "same-key-1");
        var second = paymentService.chargeInternal(req, "same-key-1");
        assertFalse(first.replayed());
        assertTrue(second.replayed());
        assertEquals(first.value().paymentId(), second.value().paymentId());
        assertEquals(92_000, walletBalance(userId, "demo_balance"));
        assertEquals(2, ledgerCount(userId)); // 1 ADMIN_CREDIT + 1 REAL_PAYMENT

        ChargeRequest differentAmount = new ChargeRequest(
                userId, PaymentPurpose.ORDER_PAYMENT, PaymentMethod.WALLET,
                9_000L, orderId, OrderType.PURCHASE_ORDER, null, "idem");
        PaymentException conflict = assertThrows(PaymentException.class,
                () -> paymentService.chargeInternal(differentAmount, "same-key-1"));
        assertEquals("IDEMPOTENCY_CONFLICT", conflict.getErrorCode());
        assertEquals(92_000, walletBalance(userId, "demo_balance"));
    }

    @Test
    void concurrentSameIdempotencyKeyDebitsOnlyOnce() throws Exception {
        UUID userId = UUID.randomUUID();
        creditDemo(userId, 100_000, "credit-" + userId);
        UUID orderId = UUID.randomUUID();
        ChargeRequest req = new ChargeRequest(
                userId, PaymentPurpose.ORDER_PAYMENT, PaymentMethod.WALLET,
                8_000L, orderId, OrderType.PURCHASE_ORDER, null, "idem-race");
        String key = "race-key-" + userId;

        int threads = 8;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<UUID>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    start.await(5, TimeUnit.SECONDS);
                    return paymentService.chargeInternal(req, key).value().paymentId();
                }));
            }
            start.countDown();
            UUID paymentId = null;
            for (Future<UUID> future : futures) {
                UUID id = future.get(20, TimeUnit.SECONDS);
                if (paymentId == null) paymentId = id;
                assertEquals(paymentId, id, "Mọi request cùng key phải trả cùng paymentId");
            }
        } finally {
            pool.shutdownNow();
        }

        assertEquals(92_000, walletBalance(userId, "demo_balance"));
        assertEquals(2, ledgerCount(userId)); // 1 ADMIN_CREDIT + 1 REAL_PAYMENT
        Long payments = jdbcTemplate.queryForObject(
                "select count(*) from payments where idempotency_key is not null", Long.class);
        assertEquals(1L, payments);
    }

    @Test
    void refundAllocatesByPocketAndUpdatesPaymentStatus() {
        UUID userId = UUID.randomUUID();
        creditDemo(userId, 5_000, "credit-" + userId);
        jdbcTemplate.update("update wallets set real_balance = 25000 where user_id = ?", userId);
        UUID orderId = UUID.randomUUID();
        ChargeRequest req = new ChargeRequest(
                userId, PaymentPurpose.ORDER_PAYMENT, PaymentMethod.WALLET,
                20_000L, orderId, OrderType.PURCHASE_ORDER, null, "order-pay");
        ChargeResponse charge = paymentService.chargeInternal(req, "pay-" + userId).value();
        assertEquals(0, walletBalance(userId, "demo_balance"));
        assertEquals(10_000, walletBalance(userId, "real_balance"));

        // Hoàn một phần 10.000: ưu tiên hoàn vào túi REAL
        RefundResponse partial = paymentService.refundInternal(
                new RefundRequest(charge.paymentId(), 10_000L, RefundReason.ORDER_CANCELLED, ADMIN_ID, "partial"),
                "refund-1-" + userId).value();
        assertEquals(10_000, partial.refundedRealAmount());
        assertEquals(0, partial.refundedDemoAmount());
        assertEquals("WALLET_REAL", partial.refundDestination());
        assertEquals("PARTIALLY_REFUNDED", partial.paymentStatus());
        assertEquals(20_000, walletBalance(userId, "real_balance"));

        // Hoàn nốt 10.000 còn lại: REAL 5.000 + DEMO 5.000
        RefundResponse remaining = paymentService.refundInternal(
                new RefundRequest(charge.paymentId(), null, RefundReason.ORDER_CANCELLED, ADMIN_ID, "rest"),
                "refund-2-" + userId).value();
        assertEquals(5_000, remaining.refundedRealAmount());
        assertEquals(5_000, remaining.refundedDemoAmount());
        assertEquals("MIXED", remaining.refundDestination());
        assertEquals("REFUNDED", remaining.paymentStatus());
        assertEquals(25_000, walletBalance(userId, "real_balance"));
        assertEquals(5_000, walletBalance(userId, "demo_balance"));

        // Hoàn vượt -> 409
        PaymentException exceeds = assertThrows(PaymentException.class, () -> paymentService.refundInternal(
                new RefundRequest(charge.paymentId(), 1L, RefundReason.ADMIN_ADJUST, ADMIN_ID, "too much"),
                "refund-3-" + userId));
        assertEquals("PAYMENT_ALREADY_REFUNDED", exceeds.getErrorCode());
    }

    @Test
    void adminCreditRequiresAuditAndCreditsDemoPocket() {
        UUID userId = UUID.randomUUID();
        var result = walletService.adminCredit(
                userId, new AdminCreditRequest(15_000, "Bù demo sự kiện"), ADMIN_ID, "admin-credit-audit");
        assertEquals(15_000, result.value().demoBalance());
        assertEquals(0, result.value().realBalance());
        assertEquals(15_000, walletBalance(userId, "demo_balance"));

        var replay = walletService.adminCredit(
                userId, new AdminCreditRequest(15_000, "Bù demo sự kiện"), ADMIN_ID, "admin-credit-audit");
        assertTrue(replay.replayed());
        assertEquals(15_000, walletBalance(userId, "demo_balance"));

        String note = jdbcTemplate.queryForObject(
                "select note from wallet_transactions where transaction_type = 'ADMIN_CREDIT'", String.class);
        assertEquals("Bù demo sự kiện", note);
        Long createdBy = jdbcTemplate.queryForObject(
                "select count(*) from wallet_transactions where created_by = ?", Long.class, ADMIN_ID);
        assertEquals(1L, createdBy);
    }

    @Test
    void ledgerIsAppendOnlyAtDatabaseLevel() {
        UUID userId = UUID.randomUUID();
        creditDemo(userId, 5_000, "credit-" + userId);
        UUID txId = jdbcTemplate.queryForObject(
                "select id from wallet_transactions where user_id = ?", UUID.class, userId);

        DataAccessException updateEx = assertThrows(DataAccessException.class,
                () -> jdbcTemplate.update("update wallet_transactions set note = 'hack' where id = ?", txId));
        assertTrue(String.valueOf(updateEx.getMostSpecificCause().getMessage()).contains("append-only"));

        DataAccessException deleteEx = assertThrows(DataAccessException.class,
                () -> jdbcTemplate.update("delete from wallet_transactions where id = ?", txId));
        assertTrue(String.valueOf(deleteEx.getMostSpecificCause().getMessage()).contains("append-only"));
    }

    @Test
    void reconciliationDetectsLedgerMismatch() {
        UUID userId = UUID.randomUUID();
        creditDemo(userId, 5_000, "credit-" + userId);
        var ok = reconciliationService.run(ADMIN_ID, com.homesos247.payment.domain.enums.PaymentTypes.TriggerSource.MANUAL);
        assertEquals("OK", ok.status());
        assertEquals(0, ok.mismatchesCount());

        jdbcTemplate.update("update wallets set demo_balance = demo_balance + 1 where user_id = ?", userId);
        var mismatch = reconciliationService.run(ADMIN_ID, com.homesos247.payment.domain.enums.PaymentTypes.TriggerSource.MANUAL);
        assertEquals("MISMATCH", mismatch.status());
        assertEquals(1, mismatch.mismatchesCount());
        assertEquals("DEMO", mismatch.mismatches().get(0).pocket());
    }
}
