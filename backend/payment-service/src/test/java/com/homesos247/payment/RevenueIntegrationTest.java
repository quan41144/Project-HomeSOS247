package com.homesos247.payment;

import com.homesos247.payment.exception.PaymentException;
import org.junit.jupiter.api.Test;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class RevenueIntegrationTest extends PaymentIntegrationTestBase {

    private void insertLedger(
            UUID walletId,
            UUID userId,
            String type,
            String pocket,
            String direction,
            long amount,
            String counterAccount,
            Instant createdAt
    ) {
        boolean adminCredit = "ADMIN_CREDIT".equals(type);
        jdbcTemplate.update("""
                        insert into wallet_transactions (
                            wallet_id, user_id, transaction_type, pocket, direction, amount,
                            balance_after_real, balance_after_demo, entry_group_id, counter_account,
                            created_by, note, created_at
                        ) values (?, ?, ?, ?, ?, ?, 0, 0, gen_random_uuid(), ?, ?, ?, ?)
                        """,
                walletId, userId, type, pocket, direction, amount, counterAccount,
                adminCredit ? ADMIN_ID : null,
                adminCredit ? "Test admin credit" : null,
                Timestamp.from(createdAt));
    }

    @Test
    void summarySeparatesTwoRevenueLinesAndExcludesTopupAdminAndLateRefund() {
        UUID userId = UUID.randomUUID();
        UUID walletId = walletService.getOrCreateWallet(userId).id();
        Instant now = Instant.now();

        insertLedger(walletId, userId, "TOPUP_VIETQR", "REAL", "CREDIT", 100_000, "PROVIDER_CLEARING", now);
        insertLedger(walletId, userId, "ADMIN_CREDIT", "DEMO", "CREDIT", 50_000, "SYSTEM_DEMO_GRANT", now);
        insertLedger(walletId, userId, "REAL_PAYMENT", "REAL", "DEBIT", 30_000, "ORDER_REVENUE_CLEARING", now);
        insertLedger(walletId, userId, "REAL_PAYMENT_REFUND", "REAL", "CREDIT", 10_000, "ORDER_REVENUE_CLEARING", now);
        insertLedger(walletId, userId, "DEMO_CREDIT", "DEMO", "DEBIT", 20_000, "DEMO_REVENUE_CLEARING", now);
        insertLedger(walletId, userId, "DEMO_CREDIT_REFUND", "DEMO", "CREDIT", 5_000, "DEMO_REVENUE_CLEARING", now);
        insertLedger(walletId, userId, "LATE_PAYMENT_REFUND", "REAL", "CREDIT", 5_000, "PROVIDER_CLEARING", now);

        var summary = revenueService.summary(null, null);

        assertEquals(20_000, summary.realRevenue());
        assertEquals(30_000, summary.realPaymentGross());
        assertEquals(10_000, summary.realPaymentRefund());
        assertEquals(15_000, summary.demoOrderValue());
        assertEquals(20_000, summary.demoCreditGross());
        assertEquals(5_000, summary.demoCreditRefund());
        assertEquals(100_000, summary.netTopup());
        assertEquals(5_000, summary.latePaymentRefundTotal());
        assertEquals(50_000, summary.adminCreditTotal());
        assertEquals("Asia/Ho_Chi_Minh", summary.timezone());

        var daily = revenueService.daily(null, null);
        assertEquals(1, daily.size());
        assertEquals(20_000, daily.get(0).realRevenue());
        assertEquals(15_000, daily.get(0).demoOrderValue());
    }

    @Test
    void dayBoundaryUsesVietnamTimezoneNotUtc() {
        UUID userId = UUID.randomUUID();
        UUID walletId = walletService.getOrCreateWallet(userId).id();

        insertLedger(walletId, userId, "REAL_PAYMENT", "REAL", "DEBIT", 10_000,
                "ORDER_REVENUE_CLEARING", Instant.parse("2026-01-10T16:59:59Z"));
        insertLedger(walletId, userId, "REAL_PAYMENT", "REAL", "DEBIT", 20_000,
                "ORDER_REVENUE_CLEARING", Instant.parse("2026-01-10T17:00:00Z"));
        insertLedger(walletId, userId, "DEMO_CREDIT", "DEMO", "DEBIT", 5_000,
                "DEMO_REVENUE_CLEARING", Instant.parse("2026-01-11T16:59:59Z"));
        insertLedger(walletId, userId, "DEMO_CREDIT", "DEMO", "DEBIT", 7_000,
                "DEMO_REVENUE_CLEARING", Instant.parse("2026-01-11T17:00:00Z"));

        var summary = revenueService.summary("2026-01-11", "2026-01-11");
        assertEquals(Instant.parse("2026-01-10T17:00:00Z"), summary.from());
        assertEquals(Instant.parse("2026-01-11T17:00:00Z"), summary.to());
        assertEquals(20_000, summary.realRevenue());
        assertEquals(5_000, summary.demoOrderValue());

        var daily = revenueService.daily("2026-01-11", "2026-01-11");
        assertEquals(1, daily.size());
        assertEquals("2026-01-11", daily.get(0).date());
        assertEquals(20_000, daily.get(0).realRevenue());
        assertEquals(5_000, daily.get(0).demoOrderValue());

        PaymentException invalid = assertThrows(PaymentException.class,
                () -> revenueService.summary("2026-01-12", "2026-01-11"));
        assertEquals("INVALID_TIME_RANGE", invalid.getErrorCode());
    }

    @Test
    void cashReconciledRevenueCountedSeparatelyOnlyAfterAdminReconciliation() {
        UUID userId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();
        Instant now = Instant.now();

        jdbcTemplate.update("""
                        insert into payments (user_id, order_id, order_type, purpose, method, amount, status, cash_admin_reconciled_at, created_at, updated_at)
                        values (?, ?, 'PURCHASE_ORDER', 'ORDER_PAYMENT', 'CASH', 50000, 'COMPLETED', ?, now(), now())
                        """, userId, orderId, Timestamp.from(now));
        jdbcTemplate.update("""
                        insert into payments (user_id, order_id, order_type, purpose, method, amount, status, created_at, updated_at)
                        values (?, ?, 'PURCHASE_ORDER', 'ORDER_PAYMENT', 'CASH', 70000, 'COMPLETED', now(), now())
                        """, userId, UUID.randomUUID());

        var summary = revenueService.summary(null, null);
        assertEquals(0, summary.realRevenue());
        assertEquals(50_000, summary.cashReconciledRevenue());
    }
}
