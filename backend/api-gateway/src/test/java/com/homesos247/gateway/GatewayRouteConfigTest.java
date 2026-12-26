package com.homesos247.gateway;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.*;

class GatewayRouteConfigTest {

    private String applicationYml() throws Exception {
        try (var stream = Objects.requireNonNull(getClass().getResourceAsStream("/application.yml"))) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    @Test
    void declaresRoutesForAllFiveServices() throws Exception {
        String yml = applicationYml();
        assertTrue(yml.contains("id: ai-assistant-service"));
        assertTrue(yml.contains("uri: ${AI_SERVICE_URL:http://localhost:8090}"));
        assertTrue(yml.contains("Path=/api/v1/ai/**"));

        assertTrue(yml.contains("id: commerce-service"));
        assertTrue(yml.contains("uri: ${COMMERCE_SERVICE_URL:http://localhost:8082}"));
        assertTrue(yml.contains("/api/v1/catalog/**"));
        assertTrue(yml.contains("/api/v1/admin/catalog/**"));

        assertTrue(yml.contains("id: payment-service"));
        assertTrue(yml.contains("uri: ${PAYMENT_SERVICE_URL:http://localhost:8083}"));
        assertTrue(yml.contains("/api/v1/payments/**"));
        assertTrue(yml.contains("/api/v1/webhooks/**"));

        assertTrue(yml.contains("id: user-staff-service"));
        assertTrue(yml.contains("uri: ${USER_STAFF_SERVICE_URL:http://localhost:8081}"));
    }

    @Test
    void aiRouteIsNotShadowedByUserStaffAndAllowsLongSseTimeout() throws Exception {
        String yml = applicationYml();
        assertTrue(yml.indexOf("id: ai-assistant-service") < yml.indexOf("id: user-staff-service"));
        assertTrue(yml.indexOf("id: commerce-service") < yml.indexOf("id: user-staff-service"),
                "Route /api/v1/admin/catalog/** phải đứng trước /api/v1/admin/** của user-staff");
        assertTrue(yml.contains("response-timeout: 300000"));
        assertTrue(yml.contains("allowed-origins: ${CORS_ALLOWED_ORIGINS:"));
        assertFalse(yml.contains("allowedOrigins: \"*\""));
    }
}
