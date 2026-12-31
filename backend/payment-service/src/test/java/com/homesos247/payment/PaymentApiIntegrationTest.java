package com.homesos247.payment;

import com.homesos247.payment.domain.enums.PaymentTypes.OrderType;
import com.homesos247.payment.domain.enums.PaymentTypes.PaymentMethod;
import com.homesos247.payment.domain.enums.PaymentTypes.PaymentPurpose;
import com.homesos247.payment.dto.PaymentDtos.GenerateVietQrRequest;
import com.homesos247.payment.dto.PaymentDtos.SimulateWebhookRequest;
import com.homesos247.payment.dto.PaymentDtos.VietQrResponse;
import com.homesos247.payment.service.WebhookSignatureVerifier;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PaymentApiIntegrationTest extends PaymentIntegrationTestBase {

    private static final String SEPAY_SECRET = "test-sepay-hmac-secret";

    @Test
    void webhookRequiresInternalTokenAndValidSignatureButNoUserHeaders() throws Exception {
        UUID userId = UUID.randomUUID();
        VietQrResponse qr = vietQrService.generate(
                userId,
                new GenerateVietQrRequest(PaymentPurpose.WALLET_TOPUP, 5_000, null, null, null),
                "api-qr-1"
        ).value();
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("id", "SP-API-1");
        payload.put("transferAmount", 5_000);
        payload.put("content", "CK " + qr.paymentCode());
        payload.put("transferType", "in");
        payload.put("transactionDate", Instant.now().toString());
        String body = objectMapper.writeValueAsString(payload);

        // Thiếu X-Internal-Token (gọi trực tiếp service không qua Gateway) -> 403
        mockMvc.perform(post("/api/v1/webhooks/sepay")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN_BYPASS"));

        // Có internal token nhưng sai chữ ký -> 401
        mockMvc.perform(post("/api/v1/webhooks/sepay")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-Signature", "bad-signature")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.errorCode").value("INVALID_WEBHOOK_SIGNATURE"));

        // Có internal token + chữ ký đúng, KHÔNG cần X-User-* -> 200
        mockMvc.perform(post("/api/v1/webhooks/sepay")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-Signature", WebhookSignatureVerifier.hmacSha256Hex(body, SEPAY_SECRET))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.status").value("MATCHED"));
        org.junit.jupiter.api.Assertions.assertEquals(5_000, walletBalance(userId, "real_balance"));
    }

    @Test
    void adminCreditRequiresAdminRoleAndIdempotencyKeyAndReplays() throws Exception {
        UUID targetUser = UUID.randomUUID();
        String body = objectMapper.writeValueAsString(Map.of("amount", 10_000, "note", "Demo test"));

        // CUSTOMER bị 403
        mockMvc.perform(post("/api/v1/wallets/{userId}/admin-credit", targetUser)
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", UUID.randomUUID().toString())
                        .header("X-User-Role", "CUSTOMER")
                        .header("Idempotency-Key", "adm-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden());

        // ADMIN thiếu Idempotency-Key -> 400
        mockMvc.perform(post("/api/v1/wallets/{userId}/admin-credit", targetUser)
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", ADMIN_ID.toString())
                        .header("X-User-Role", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));

        // ADMIN có key -> 200, lần 2 replay
        mockMvc.perform(post("/api/v1/wallets/{userId}/admin-credit", targetUser)
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", ADMIN_ID.toString())
                        .header("X-User-Role", "ADMIN")
                        .header("Idempotency-Key", "adm-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "false"))
                .andExpect(jsonPath("$.data.demoBalance").value(10000));

        mockMvc.perform(post("/api/v1/wallets/{userId}/admin-credit", targetUser)
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", ADMIN_ID.toString())
                        .header("X-User-Role", "ADMIN")
                        .header("Idempotency-Key", "adm-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"));
        org.junit.jupiter.api.Assertions.assertEquals(10_000, walletBalance(targetUser, "demo_balance"));
    }

    @Test
    void internalChargeEndpointRequiresTokenAndSupportsIdempotency() throws Exception {
        UUID userId = UUID.randomUUID();
        creditDemo(userId, 20_000, "credit-internal");
        UUID orderId = UUID.randomUUID();
        String body = objectMapper.writeValueAsString(Map.of(
                "userId", userId.toString(),
                "purpose", "ORDER_PAYMENT",
                "method", "WALLET",
                "amount", 8_000,
                "orderId", orderId.toString(),
                "orderType", "PURCHASE_ORDER",
                "note", "internal api"
        ));

        mockMvc.perform(post("/internal/payments/charge")
                        .header("Idempotency-Key", "int-charge-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN_BYPASS"));

        mockMvc.perform(post("/internal/payments/charge")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("Idempotency-Key", "int-charge-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "false"))
                .andExpect(jsonPath("$.data.status").value("COMPLETED"));

        mockMvc.perform(post("/internal/payments/charge")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("Idempotency-Key", "int-charge-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replayed", "true"));
        org.junit.jupiter.api.Assertions.assertEquals(12_000, walletBalance(userId, "demo_balance"));
    }

    @Test
    void revenueAndAdminEndpointsEnforceRoleAndReturnData() throws Exception {
        mockMvc.perform(get("/api/v1/revenue/summary")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", UUID.randomUUID().toString())
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/revenue/summary")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", ADMIN_ID.toString())
                        .header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.realRevenue").value(0))
                .andExpect(jsonPath("$.data.demoOrderValue").value(0));

        mockMvc.perform(post("/api/v1/payments/admin/reconciliation/run")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", ADMIN_ID.toString())
                        .header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("OK"));

        mockMvc.perform(get("/api/v1/payments/admin/unmatched-transfers")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", ADMIN_ID.toString())
                        .header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(0));
    }

    @Test
    void vietQrOwnershipAndWalletMeEndpointWork() throws Exception {
        UUID userA = UUID.randomUUID();
        UUID userB = UUID.randomUUID();
        String genBody = objectMapper.writeValueAsString(Map.of(
                "purpose", "WALLET_TOPUP",
                "amount", 5_000
        ));

        String responseJson = mockMvc.perform(post("/api/v1/vietqr/generate")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", userA.toString())
                        .header("X-User-Role", "CUSTOMER")
                        .header("Idempotency-Key", "vqr-api-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(genBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        String paymentCode = objectMapper.readTree(responseJson).path("data").path("paymentCode").asText();

        // Chủ mã xem được
        mockMvc.perform(get("/api/v1/vietqr/{code}", paymentCode)
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", userA.toString())
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.paymentCode").value(paymentCode));

        // Người khác bị 403 (chống IDOR)
        mockMvc.perform(get("/api/v1/vietqr/{code}", paymentCode)
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", userB.toString())
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isForbidden());

        // Ví tạo lười cho userA
        mockMvc.perform(get("/api/v1/wallets/me")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", userA.toString())
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(userA.toString()))
                .andExpect(jsonPath("$.data.realBalance").value(0))
                .andExpect(jsonPath("$.data.demoBalance").value(0));
    }

    @Test
    void customerWalletPayEndpointWorksAndRejectsInsufficientBalance() throws Exception {
        UUID userId = UUID.randomUUID();
        creditDemo(userId, 5_000, "credit-pub");
        String body = objectMapper.writeValueAsString(Map.of(
                "orderId", UUID.randomUUID().toString(),
                "orderType", "PURCHASE_ORDER",
                "amount", 8_000,
                "note", "too much"
        ));

        mockMvc.perform(post("/api/v1/payments/wallet/pay")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", userId.toString())
                        .header("X-User-Role", "CUSTOMER")
                        .header("Idempotency-Key", "pub-pay-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.errorCode").value("INSUFFICIENT_BALANCE"))
                .andExpect(jsonPath("$.data.missingAmount").value(3000));
    }

    @Test
    void vietQrGenerateIsRateLimitedPerUser() throws Exception {
        UUID userId = UUID.randomUUID();
        String genBody = objectMapper.writeValueAsString(Map.of(
                "purpose", "WALLET_TOPUP",
                "amount", 5_000
        ));
        // application-test.yml đặt rate-limit-per-minute=5
        for (int i = 0; i < 5; i++) {
            mockMvc.perform(post("/api/v1/vietqr/generate")
                            .header("X-Internal-Token", INTERNAL_TOKEN)
                            .header("X-User-Id", userId.toString())
                            .header("X-User-Role", "CUSTOMER")
                            .header("Idempotency-Key", "vqr-rate-" + i)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(genBody))
                    .andExpect(status().isOk());
        }

        mockMvc.perform(post("/api/v1/vietqr/generate")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", userId.toString())
                        .header("X-User-Role", "CUSTOMER")
                        .header("Idempotency-Key", "vqr-rate-6")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(genBody))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.errorCode").value("RATE_LIMITED"))
                .andExpect(jsonPath("$.data.retryAfterSeconds").isNumber());

        // User khác vẫn tạo được bình thường
        mockMvc.perform(post("/api/v1/vietqr/generate")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", UUID.randomUUID().toString())
                        .header("X-User-Role", "CUSTOMER")
                        .header("Idempotency-Key", "vqr-other-user")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(genBody))
                .andExpect(status().isOk());
    }

    @Test
    void adminCanReadBankTransfersAndWebhookEventsWithFilters() throws Exception {
        UUID userId = UUID.randomUUID();
        VietQrResponse qr = vietQrService.generate(
                userId,
                new GenerateVietQrRequest(PaymentPurpose.WALLET_TOPUP, 5_000, null, null, null),
                "qr-admin-audit"
        ).value();
        webhookService.simulate(new SimulateWebhookRequest(
                "SEPAY", "SP-ADMIN-AUDIT-1", 5_000, "CK " + qr.paymentCode(),
                "0123456789", "in", Instant.now(), null));

        // CUSTOMER bị 403
        mockMvc.perform(get("/api/v1/payments/admin/bank-transfers")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", userId.toString())
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/payments/admin/webhook-events")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", userId.toString())
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isForbidden());

        // ADMIN lọc bank_transfers theo provider + matchStatus
        String listJson = mockMvc.perform(get("/api/v1/payments/admin/bank-transfers")
                        .param("provider", "SEPAY")
                        .param("matchStatus", "MATCHED")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", ADMIN_ID.toString())
                        .header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].providerTxId").value("SP-ADMIN-AUDIT-1"))
                .andExpect(jsonPath("$.data.content[0].rawPayload").value(org.hamcrest.Matchers.nullValue()))
                .andReturn().getResponse().getContentAsString();
        String transferId = objectMapper.readTree(listJson).path("data").path("content").get(0).path("id").asText();

        // Chi tiết bank_transfer có rawPayload
        mockMvc.perform(get("/api/v1/payments/admin/bank-transfers/{id}", transferId)
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", ADMIN_ID.toString())
                        .header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rawPayload").isString());

        // ADMIN lọc webhook_events theo provider + providerTxId
        String eventsJson = mockMvc.perform(get("/api/v1/payments/admin/webhook-events")
                        .param("provider", "SEPAY")
                        .param("providerTxId", "SP-ADMIN-AUDIT-1")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", ADMIN_ID.toString())
                        .header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].providerTxId").value("SP-ADMIN-AUDIT-1"))
                .andExpect(jsonPath("$.data.content[0].signatureValid").value(true))
                .andReturn().getResponse().getContentAsString();
        String eventId = objectMapper.readTree(eventsJson).path("data").path("content").get(0).path("id").asText();

        mockMvc.perform(get("/api/v1/payments/admin/webhook-events/{id}", eventId)
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", ADMIN_ID.toString())
                        .header("X-User-Role", "ADMIN"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.rawPayload").isString());
    }
}
