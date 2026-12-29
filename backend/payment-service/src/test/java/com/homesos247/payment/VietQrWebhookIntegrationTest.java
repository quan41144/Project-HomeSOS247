package com.homesos247.payment;

import com.homesos247.payment.domain.enums.PaymentTypes.OrderType;
import com.homesos247.payment.domain.enums.PaymentTypes.PaymentPurpose;
import com.homesos247.payment.domain.enums.PaymentTypes.UnmatchedStatus;
import com.homesos247.payment.dto.PaymentDtos.GenerateVietQrRequest;
import com.homesos247.payment.dto.PaymentDtos.ResolveUnmatchedRequest;
import com.homesos247.payment.dto.PaymentDtos.SimulateWebhookRequest;
import com.homesos247.payment.dto.PaymentDtos.VietQrResponse;
import com.homesos247.payment.exception.PaymentException;
import com.homesos247.payment.service.WebhookSignatureVerifier;
import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class VietQrWebhookIntegrationTest extends PaymentIntegrationTestBase {

    private static final String SEPAY_SECRET = "test-sepay-hmac-secret";

    private String sepayBody(String txId, long amount, String content, String transferDate) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("id", txId);
        payload.put("gateway", "MB");
        payload.put("transactionDate", transferDate == null ? Instant.now().toString() : transferDate);
        payload.put("accountNumber", "0123456789");
        payload.put("content", content);
        payload.put("transferType", "in");
        payload.put("transferAmount", amount);
        return objectMapper.writeValueAsString(payload);
    }

    private Map<String, String> sepayHeaders(String rawBody) {
        return Map.of("X-Signature", WebhookSignatureVerifier.hmacSha256Hex(rawBody, SEPAY_SECRET));
    }

    private VietQrResponse generateTopup(UUID userId, long amount, String key) {
        return vietQrService.generate(
                userId,
                new GenerateVietQrRequest(PaymentPurpose.WALLET_TOPUP, amount, null, null, null),
                key
        ).value();
    }

    @Test
    void generateVietQrCreates14MinuteExpiryAndIsIdempotent() {
        UUID userId = UUID.randomUUID();
        VietQrResponse qr = generateTopup(userId, 5_000, "qr-key-1");
        assertTrue(qr.paymentCode().startsWith("HS247"));
        assertEquals("PENDING", qr.status());
        assertEquals(5_000, qr.amount());
        Duration ttl = Duration.between(qr.createdAt(), qr.expiresAt());
        assertEquals(Duration.ofMinutes(14), ttl);
        assertTrue(ttl.compareTo(Duration.ofMinutes(15)) < 0, "payment_code phải hết hạn trước giữ kho 15 phút");
        assertTrue(qr.qrImageUrl().contains("amount=5000"));
        assertTrue(qr.qrImageUrl().contains("addInfo=" + qr.paymentCode()));

        var replay = vietQrService.generate(
                userId,
                new GenerateVietQrRequest(PaymentPurpose.WALLET_TOPUP, 5_000, null, null, null),
                "qr-key-1");
        assertTrue(replay.replayed());
        assertEquals(qr.paymentCode(), replay.value().paymentCode());
    }

    @Test
    void sepayWebhookMatchesTopupAndDeduplicatesProviderTxId() {
        UUID userId = UUID.randomUUID();
        VietQrResponse qr = generateTopup(userId, 5_000, "qr-" + userId);
        String body = sepayBody("SP-1001", 5_000, "CK " + qr.paymentCode(), null);

        var first = webhookService.process("sepay", sepayHeaders(body), body);
        assertTrue(first.accepted());
        assertFalse(first.duplicate());
        assertEquals("MATCHED", first.status());
        assertEquals(5_000, walletBalance(userId, "real_balance"));
        assertEquals(1, ledgerCount(userId));

        // Gửi lại y hệt
        var second = webhookService.process("sepay", sepayHeaders(body), body);
        assertTrue(second.duplicate());
        assertEquals(5_000, walletBalance(userId, "real_balance"));

        // Cùng provider_tx_id nhưng event khác (nội dung khác) vẫn không cộng trùng
        String differentEvent = sepayBody("SP-1001", 5_000, "CK " + qr.paymentCode() + " retry", null);
        var third = webhookService.process("sepay", sepayHeaders(differentEvent), differentEvent);
        assertTrue(third.duplicate());
        assertEquals(5_000, walletBalance(userId, "real_balance"));
        assertEquals(1, ledgerCount(userId));

        Long bankTransfers = jdbcTemplate.queryForObject("select count(*) from bank_transfers", Long.class);
        assertEquals(1L, bankTransfers);
        assertEquals("PAID", jdbcTemplate.queryForObject(
                "select status from vietqr_payment_codes where payment_code = ?", String.class, qr.paymentCode()));
        assertEquals("COMPLETED", jdbcTemplate.queryForObject(
                "select status from payments where id = ?", String.class, qr.paymentId()));
    }

    @Test
    void concurrentDuplicateWebhooksCreditOnlyOnce() throws Exception {
        UUID userId = UUID.randomUUID();
        VietQrResponse qr = generateTopup(userId, 5_000, "qr-race-" + userId);
        String body = sepayBody("SP-RACE-1", 5_000, "CK " + qr.paymentCode(), null);
        Map<String, String> headers = sepayHeaders(body);

        int threads = 4;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            List<Future<?>> futures = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                futures.add(pool.submit(() -> {
                    start.await(5, TimeUnit.SECONDS);
                    return webhookService.process("sepay", headers, body);
                }));
            }
            start.countDown();
            for (Future<?> future : futures) {
                future.get(15, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertEquals(5_000, walletBalance(userId, "real_balance"));
        assertEquals(1, ledgerCount(userId));
        Long bankTransfers = jdbcTemplate.queryForObject("select count(*) from bank_transfers", Long.class);
        assertEquals(1L, bankTransfers);
    }

    @Test
    void invalidSignatureIsRejectedWithoutSideEffects() {
        UUID userId = UUID.randomUUID();
        VietQrResponse qr = generateTopup(userId, 5_000, "qr-bad-sig");
        String body = sepayBody("SP-BAD", 5_000, "CK " + qr.paymentCode(), null);

        PaymentException ex = assertThrows(PaymentException.class,
                () -> webhookService.process("sepay", Map.of("X-Signature", "invalid"), body));
        assertEquals("INVALID_WEBHOOK_SIGNATURE", ex.getErrorCode());
        assertEquals(0, walletBalance(userId, "real_balance"));
        Long bankTransfers = jdbcTemplate.queryForObject("select count(*) from bank_transfers", Long.class);
        assertEquals(0L, bankTransfers);
    }

    @Test
    void orderPaymentViaVietQrRecordsTwoLedgerEntriesAndRealRevenue() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        VietQrResponse qr = vietQrService.generate(
                userId,
                new GenerateVietQrRequest(PaymentPurpose.ORDER_PAYMENT, 30_000, orderId, OrderType.PURCHASE_ORDER, null),
                "qr-order-1"
        ).value();
        String body = sepayBody("SP-ORDER-1", 30_000, "TT don " + qr.paymentCode(), null);

        var result = webhookService.process("sepay", sepayHeaders(body), body);
        assertEquals("MATCHED", result.status());
        assertEquals(0, walletBalance(userId, "real_balance"));
        assertEquals(0, walletBalance(userId, "demo_balance"));
        assertEquals(2, ledgerCount(userId));
        Long groups = jdbcTemplate.queryForObject(
                "select count(distinct entry_group_id) from wallet_transactions where user_id = ?", Long.class, userId);
        assertEquals(1L, groups);
        Long allocations = jdbcTemplate.queryForObject(
                "select count(*) from payment_allocations where payment_id = ? and pocket = 'REAL' and amount = 30000",
                Long.class, qr.paymentId());
        assertEquals(1L, allocations);

        var revenue = revenueService.summary(null, null);
        assertEquals(30_000, revenue.realRevenue());
        assertEquals(0, revenue.demoOrderValue());
        assertEquals(30_000, revenue.netTopup());
    }

    @Test
    void amountMismatchCreatesUnmatchedAndAdminResolves() {
        UUID userId = UUID.randomUUID();
        VietQrResponse qr = generateTopup(userId, 5_000, "qr-mismatch");
        String body = sepayBody("SP-MISMATCH", 4_000, "CK " + qr.paymentCode(), null);

        var result = webhookService.process("sepay", sepayHeaders(body), body);
        assertEquals("UNMATCHED", result.status());
        assertEquals("AMOUNT_MISMATCH", result.reason());
        assertEquals(0, walletBalance(userId, "real_balance"));
        assertEquals(0, ledgerCount(userId));

        var page = unmatchedService.list(UnmatchedStatus.PENDING, 0, 10);
        assertEquals(1, page.totalElements());
        UUID unmatchedId = page.content().get(0).id();

        var resolved = unmatchedService.resolve(
                unmatchedId, new ResolveUnmatchedRequest(UnmatchedStatus.RESOLVED, "Đã liên hệ khách hoàn lại"), ADMIN_ID);
        assertEquals("RESOLVED", resolved.status());

        PaymentException conflict = assertThrows(PaymentException.class, () -> unmatchedService.resolve(
                unmatchedId, new ResolveUnmatchedRequest(UnmatchedStatus.IGNORED, "again"), ADMIN_ID));
        assertEquals("INVALID_STATE", conflict.getErrorCode());
    }

    @Test
    void unknownCodeAndInvalidContentAreRecordedAsUnmatched() {
        String body1 = sepayBody("SP-NOCODE", 5_000, "HS247ZZZZ9999", null);
        var r1 = webhookService.process("sepay", sepayHeaders(body1), body1);
        assertEquals("UNMATCHED", r1.status());
        assertEquals("CODE_NOT_FOUND", r1.reason());

        String body2 = sepayBody("SP-INVALID", 5_000, "chuyen khoan khong ma", null);
        var r2 = webhookService.process("sepay", sepayHeaders(body2), body2);
        assertEquals("UNMATCHED", r2.status());
        assertEquals("INVALID_CONTENT", r2.reason());

        assertEquals(2L, jdbcTemplate.queryForObject("select count(*) from bank_transfers", Long.class));
        assertEquals(2L, jdbcTemplate.queryForObject(
                "select count(*) from unmatched_bank_transfers where status = 'PENDING'", Long.class));
    }

    @Test
    void latePaymentRefundsRealBalanceAndIsExcludedFromRevenue() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        VietQrResponse qr = vietQrService.generate(
                userId,
                new GenerateVietQrRequest(PaymentPurpose.ORDER_PAYMENT, 30_000, orderId, OrderType.PURCHASE_ORDER, null),
                "qr-late-1"
        ).value();
        jdbcTemplate.update("update vietqr_payment_codes set created_at = now() - interval '20 minutes', expires_at = now() - interval '6 minutes' where payment_code = ?",
                qr.paymentCode());

        String body = sepayBody("SP-LATE-1", 30_000, "CK tre " + qr.paymentCode(), Instant.now().toString());
        var result = webhookService.process("sepay", sepayHeaders(body), body);

        assertEquals("LATE_REFUND", result.status());
        assertEquals(30_000, walletBalance(userId, "real_balance"));
        assertEquals(1, ledgerCount(userId));
        String txType = jdbcTemplate.queryForObject(
                "select transaction_type from wallet_transactions where user_id = ?", String.class, userId);
        assertEquals("LATE_PAYMENT_REFUND", txType);
        assertEquals("LATE_REFUND", jdbcTemplate.queryForObject(
                "select match_status from bank_transfers where provider_tx_id = 'SP-LATE-1'", String.class));
        assertEquals("EXPIRED", jdbcTemplate.queryForObject(
                "select status from payments where id = ?", String.class, qr.paymentId()));
        assertEquals(0L, jdbcTemplate.queryForObject(
                "select count(*) from unmatched_bank_transfers", Long.class));

        var revenue = revenueService.summary(null, null);
        assertEquals(0, revenue.realRevenue());
        assertEquals(0, revenue.netTopup());
        assertEquals(30_000, revenue.latePaymentRefundTotal());
    }

    @Test
    void payosWebhookSignatureIsVerifiedAndMatched() {
        UUID userId = UUID.randomUUID();
        VietQrResponse qr = generateTopup(userId, 5_000, "qr-payos");
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderCode", 1001);
        data.put("amount", 5_000);
        data.put("description", "CK " + qr.paymentCode());
        data.put("accountNumber", "0123456789");
        data.put("reference", "PAYOS-TX-77");
        data.put("transactionDateTime", Instant.now().toString());
        String signature = WebhookSignatureVerifier.payosDataSignature(data, "test-payos-checksum-key");
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("data", data);
        root.put("signature", signature);
        String body = objectMapper.writeValueAsString(root);

        var result = webhookService.process("payos", Map.of(), body);
        assertEquals("MATCHED", result.status());
        assertEquals(5_000, walletBalance(userId, "real_balance"));
    }

    @Test
    void simulationServiceMatchesSignedFlow() {
        UUID userId = UUID.randomUUID();
        VietQrResponse qr = generateTopup(userId, 5_000, "qr-sim");
        var result = webhookService.simulate(new SimulateWebhookRequest(
                "SEPAY", "SIM-1", 5_000, "CK " + qr.paymentCode(), "0123456789", "in", Instant.now(), null));
        assertEquals("MATCHED", result.status());
        assertEquals(5_000, walletBalance(userId, "real_balance"));
    }
}
