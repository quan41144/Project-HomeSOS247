package com.homesos247.gateway.client;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import reactor.test.StepVerifier;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HttpSessionValidationClientTest {

    @Test
    void validate_parsesApiResponseEnvelopeAndSendsInternalToken() throws Exception {
        UUID sessionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        AtomicReference<String> receivedToken = new AtomicReference<>();
        AtomicReference<String> receivedQuery = new AtomicReference<>();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/auth/sessions/" + sessionId + "/validate", exchange -> {
            receivedToken.set(exchange.getRequestHeaders().getFirst("X-Internal-Token"));
            receivedQuery.set(exchange.getRequestURI().getQuery());
            byte[] body = """
                    {"success":true,"message":"OK","errorCode":null,
                     "data":{"sessionId":"%s","userId":"%s","active":true,"status":"ACTIVE","reason":"OK"},
                     "timestamp":"%s"}
                    """.formatted(sessionId, userId, Instant.now()).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();

        try {
            HttpSessionValidationClient client = new HttpSessionValidationClient(
                    "http://127.0.0.1:" + server.getAddress().getPort(), "internal-secret");

            StepVerifier.create(client.validate(sessionId, userId).timeout(Duration.ofSeconds(5)))
                    .assertNext(result -> {
                        assertTrue(result.reachable());
                        assertTrue(result.active());
                        assertEquals("ACTIVE", result.status());
                        assertEquals(sessionId, result.sessionId());
                        assertEquals(userId, result.userId());
                    })
                    .verifyComplete();

            assertEquals("internal-secret", receivedToken.get());
            assertEquals("userId=" + userId, receivedQuery.get());
        } finally {
            server.stop(0);
        }
    }

    @Test
    void validate_replacedSession_returnsInactiveReplacedStatus() throws Exception {
        UUID sessionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/auth/sessions/" + sessionId + "/validate", exchange -> {
            byte[] body = """
                    {"success":true,"message":"OK","errorCode":null,
                     "data":{"sessionId":"%s","userId":"%s","active":false,"status":"REPLACED","reason":"REPLACED_BY_NEW_DEVICE"},
                     "timestamp":"%s"}
                    """.formatted(sessionId, userId, Instant.now()).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();

        try {
            HttpSessionValidationClient client = new HttpSessionValidationClient(
                    "http://127.0.0.1:" + server.getAddress().getPort(), "internal-secret");

            StepVerifier.create(client.validate(sessionId, userId).timeout(Duration.ofSeconds(5)))
                    .assertNext(result -> {
                        assertTrue(result.reachable());
                        assertFalse(result.active());
                        assertEquals("REPLACED", result.status());
                        assertEquals("REPLACED_BY_NEW_DEVICE", result.reason());
                    })
                    .verifyComplete();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void validate_serverError_returnsUnreachable() throws Exception {
        UUID sessionId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/internal/auth/sessions/" + sessionId + "/validate", exchange -> {
            byte[] body = "{\"success\":false,\"errorCode\":\"INTERNAL_ERROR\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(500, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();

        try {
            HttpSessionValidationClient client = new HttpSessionValidationClient(
                    "http://127.0.0.1:" + server.getAddress().getPort(), "internal-secret");

            StepVerifier.create(client.validate(sessionId, userId).timeout(Duration.ofSeconds(5)))
                    .assertNext(result -> {
                        assertFalse(result.reachable());
                        assertFalse(result.active());
                    })
                    .verifyComplete();
        } finally {
            server.stop(0);
        }
    }
}
