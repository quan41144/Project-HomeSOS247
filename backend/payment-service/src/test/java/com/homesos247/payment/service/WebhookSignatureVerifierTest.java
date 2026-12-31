package com.homesos247.payment.service;

import com.homesos247.payment.config.PaymentProperties;
import com.homesos247.payment.domain.enums.PaymentTypes.Provider;
import com.homesos247.payment.exception.PaymentException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WebhookSignatureVerifierTest {

    private PaymentProperties properties;
    private ObjectMapper objectMapper;
    private Clock clock;
    private WebhookSignatureVerifier verifier;

    @BeforeEach
    void setUp() {
        properties = new PaymentProperties();
        properties.getWebhook().setSepayHmacSecret("sepay-secret");
        properties.getWebhook().setPayosChecksumKey("payos-key");
        properties.getWebhook().setMaxTimestampSkewSeconds(300);
        objectMapper = new ObjectMapper();
        clock = Clock.fixed(Instant.parse("2026-12-29T09:00:00Z"), ZoneOffset.UTC);
        verifier = new WebhookSignatureVerifier(properties, objectMapper, clock);
    }

    @Test
    void sepayValidHmacIsAcceptedAndParsed() {
        String body = "{\"id\":12345,\"transferAmount\":5000,\"content\":\"CK HS247ABC1234\","
                + "\"accountNumber\":\"0123456789\",\"transferType\":\"in\",\"transactionDate\":\"2026-12-29 15:30:00\"}";
        String signature = WebhookSignatureVerifier.hmacSha256Hex(body, "sepay-secret");

        var verified = verifier.verifyAndParse("sepay", Map.of("X-SePay-Signature", "sha256=" + signature), body);

        assertEquals(Provider.SEPAY, verified.provider());
        assertEquals("12345", verified.providerTxId());
        assertEquals(5_000L, verified.amount());
        assertEquals("CK HS247ABC1234", verified.content());
        assertEquals(Instant.parse("2026-12-29T08:30:00Z"), verified.transferTime());
    }

    @Test
    void sepayAcceptsApiKeyWhenBothHmacAndApiKeyConfigured() {
        properties.getWebhook().setSepayApiKey("sepay-api-key");
        String body = "{\"id\":2,\"transferAmount\":5000,\"content\":\"HS247ABCD\"}";
        var verified = verifier.verifyAndParse("sepay", Map.of("Authorization", "Apikey sepay-api-key"), body);
        assertEquals(Provider.SEPAY, verified.provider());
        assertEquals("2", verified.providerTxId());
    }

    @Test
    void sepayRejectsWrongApiKeyAndMissingSignatureWhenBothConfigured() {
        properties.getWebhook().setSepayApiKey("sepay-api-key");
        String body = "{\"id\":2,\"transferAmount\":5000,\"content\":\"HS247ABCD\"}";
        PaymentException ex = assertThrows(PaymentException.class, () -> verifier.verifyAndParse(
                "sepay", Map.of("Authorization", "Apikey wrong-key"), body));
        assertEquals("INVALID_WEBHOOK_SIGNATURE", ex.getErrorCode());
    }

    @Test
    void sepayInvalidSignatureIsRejected() {
        String body = "{\"id\":1,\"transferAmount\":5000,\"content\":\"HS247ABCD\"}";
        PaymentException ex = assertThrows(PaymentException.class,
                () -> verifier.verifyAndParse("sepay", Map.of("X-Signature", "deadbeef"), body));
        assertEquals("INVALID_WEBHOOK_SIGNATURE", ex.getErrorCode());
    }

    @Test
    void sepayMissingSignatureIsRejected() {
        String body = "{\"id\":1,\"transferAmount\":5000,\"content\":\"HS247ABCD\"}";
        PaymentException ex = assertThrows(PaymentException.class,
                () -> verifier.verifyAndParse("sepay", Map.of(), body));
        assertEquals("INVALID_WEBHOOK_SIGNATURE", ex.getErrorCode());
    }

    @Test
    void sepayApiKeyFallbackWorksWhenHmacNotConfigured() {
        properties.getWebhook().setSepayHmacSecret("");
        properties.getWebhook().setSepayApiKey("sepay-api-key");
        String body = "{\"id\":2,\"transferAmount\":5000,\"content\":\"HS247ABCD\"}";
        var verified = verifier.verifyAndParse("sepay", Map.of("Authorization", "Apikey sepay-api-key"), body);
        assertEquals(Provider.SEPAY, verified.provider());
    }

    @Test
    void staleTimestampIsRejectedForReplayProtection() {
        String body = "{\"id\":3,\"transferAmount\":5000,\"content\":\"HS247ABCD\"}";
        String signature = WebhookSignatureVerifier.hmacSha256Hex(body, "sepay-secret");
        PaymentException ex = assertThrows(PaymentException.class, () -> verifier.verifyAndParse(
                "sepay",
                Map.of("X-Signature", signature, "X-Timestamp", String.valueOf(clock.instant().minusSeconds(1000).getEpochSecond())),
                body));
        assertEquals("WEBHOOK_TIMESTAMP_EXPIRED", ex.getErrorCode());
    }

    @Test
    void payosValidSignatureIsAccepted() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("orderCode", 1001);
        data.put("amount", 5000);
        data.put("description", "HS247PAYOS01");
        data.put("accountNumber", "0123456789");
        data.put("reference", "PAYOS-TX-01");
        data.put("transactionDateTime", "2026-12-29 15:30:00");
        String sig = WebhookSignatureVerifier.payosDataSignature(data, "payos-key");

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("data", data);
        root.put("signature", sig);
        String body = objectMapper.writeValueAsString(root);

        var verified = verifier.verifyAndParse("payos", Map.of(), body);
        assertEquals(Provider.PAYOS, verified.provider());
        assertEquals("PAYOS-TX-01", verified.providerTxId());
        assertEquals(5_000L, verified.amount());
        assertEquals("HS247PAYOS01", verified.content());
    }

    @Test
    void payosInvalidSignatureIsRejected() {
        String body = "{\"data\":{\"reference\":\"X\",\"amount\":5000,\"description\":\"HS247X\"},\"signature\":\"bad\"}";
        PaymentException ex = assertThrows(PaymentException.class,
                () -> verifier.verifyAndParse("payos", Map.of(), body));
        assertEquals("INVALID_WEBHOOK_SIGNATURE", ex.getErrorCode());
    }

    @Test
    void extractsPaymentCodeFromTransferContent() {
        assertEquals("HS247ABC1234", WebhookSignatureVerifier.extractPaymentCode("CK mua hang HS247ABC1234 cam on"));
        assertEquals(null, WebhookSignatureVerifier.extractPaymentCode("khong co ma"));
        assertTrue(WebhookSignatureVerifier.extractPaymentCode("hs247xyz9999").startsWith("HS247"));
    }
}
