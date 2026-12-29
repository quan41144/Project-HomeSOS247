package com.homesos247.payment;

import com.homesos247.payment.dto.PaymentDtos.AdminCreditRequest;
import com.homesos247.payment.service.IdempotencyService;
import com.homesos247.payment.service.OutboxService;
import com.homesos247.payment.service.PaymentService;
import com.homesos247.payment.service.ReconciliationService;
import com.homesos247.payment.service.RevenueService;
import com.homesos247.payment.service.UnmatchedService;
import com.homesos247.payment.service.VietQrService;
import com.homesos247.payment.service.WalletService;
import com.homesos247.payment.service.WebhookService;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.ObjectMapper;

import java.util.UUID;

@SpringBootTest
@ActiveProfiles("test")
public abstract class PaymentIntegrationTestBase {

    protected static final String INTERNAL_TOKEN = "test-internal-token-value";
    protected static final UUID ADMIN_ID = UUID.fromString("aaaaaaaa-aaaa-aaaa-aaaa-aaaaaaaaaaaa");

    @Autowired protected WebApplicationContext webApplicationContext;
    @Autowired @Qualifier("springSecurityFilterChain") protected Filter springSecurityFilterChain;
    @Autowired protected JdbcTemplate jdbcTemplate;
    @Autowired protected ObjectMapper objectMapper;
    @Autowired protected WalletService walletService;
    @Autowired protected PaymentService paymentService;
    @Autowired protected VietQrService vietQrService;
    @Autowired protected WebhookService webhookService;
    @Autowired protected RevenueService revenueService;
    @Autowired protected ReconciliationService reconciliationService;
    @Autowired protected UnmatchedService unmatchedService;
    @Autowired protected OutboxService outboxService;
    @Autowired protected IdempotencyService idempotencyService;

    protected MockMvc mockMvc;

    @BeforeEach
    void setUpBase() {
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext)
                .addFilters(springSecurityFilterChain)
                .build();
        cleanDatabase();
    }

    protected void cleanDatabase() {
        jdbcTemplate.execute("ALTER TABLE wallet_transactions DISABLE TRIGGER ALL");
        jdbcTemplate.execute("TRUNCATE TABLE "
                + "payment_webhook_events, unmatched_bank_transfers, wallet_transactions, bank_transfers, "
                + "payment_allocations, vietqr_payment_codes, payment_refunds, payments, wallets, "
                + "idempotency_keys, payment_outbox_events, reconciliation_runs RESTART IDENTITY CASCADE");
        jdbcTemplate.execute("ALTER TABLE wallet_transactions ENABLE TRIGGER ALL");
    }

    protected void creditDemo(UUID userId, long amount, String key) {
        walletService.adminCredit(userId, new AdminCreditRequest(amount, "Test credit demo"), ADMIN_ID, key);
    }

    protected long walletBalance(UUID userId, String column) {
        var values = jdbcTemplate.queryForList(
                "select " + column + " from wallets where user_id = ?", Long.class, userId);
        return values.isEmpty() || values.get(0) == null ? 0L : values.get(0);
    }

    protected long ledgerCount(UUID userId) {
        Long count = jdbcTemplate.queryForObject(
                "select count(*) from wallet_transactions where user_id = ?", Long.class, userId);
        return count == null ? 0L : count;
    }
}
