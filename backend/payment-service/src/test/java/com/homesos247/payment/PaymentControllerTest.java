package com.homesos247.payment;

import com.homesos247.common.security.InternalTokenAuthFilter;
import com.homesos247.common.web.GlobalExceptionHandler;
import com.homesos247.payment.service.OutboxService;
import com.homesos247.payment.service.PaymentService;
import com.homesos247.payment.service.ReconciliationService;
import com.homesos247.payment.service.UnmatchedService;
import com.homesos247.payment.service.WebhookService;
import com.homesos247.payment.web.InternalPaymentController;
import com.homesos247.payment.web.PaymentController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PaymentControllerTest {

    private static final String INTERNAL_TOKEN = "test-internal-token-value";

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        PaymentController paymentController = new PaymentController(
                mock(PaymentService.class),
                mock(UnmatchedService.class),
                mock(ReconciliationService.class),
                mock(OutboxService.class),
                mock(com.homesos247.payment.service.AdminAuditService.class)
        );
        InternalPaymentController internalController = new InternalPaymentController(
                mock(PaymentService.class),
                mock(com.homesos247.payment.service.IdempotencyService.class),
                mock(WebhookService.class)
        );
        mockMvc = MockMvcBuilders
                .standaloneSetup(paymentController, internalController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(new InternalTokenAuthFilter(INTERNAL_TOKEN))
                .build();
    }

    @Test
    void paymentEndpointWithoutInternalTokenReturns403Bypass() throws Exception {
        mockMvc.perform(get("/api/v1/payments/ping"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN_BYPASS"));
    }

    @Test
    void paymentEndpointWithTokenAndIdentityReturnsApiResponse() throws Exception {
        mockMvc.perform(get("/api/v1/payments/ping")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", "staff-1")
                        .header("X-User-Role", "STAFF"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.service").value("payment-service"))
                .andExpect(jsonPath("$.data.userId").value("staff-1"))
                .andExpect(jsonPath("$.data.role").value("STAFF"));
    }

    @Test
    void internalPingRequiresInternalToken() throws Exception {
        mockMvc.perform(get("/internal/payments/ping"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN_BYPASS"));

        mockMvc.perform(get("/internal/payments/ping")
                        .header("X-Internal-Token", INTERNAL_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
