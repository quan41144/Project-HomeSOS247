package com.homesos247.gateway.filter;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class JwtGatewayFilterTest {

    private static final String INTERNAL_TOKEN = "test-internal-service-token-value";
    private static final String JWT_SECRET = "this-is-a-test-jwt-secret-key-at-least-32-bytes-long";

    private SecretKey signingKey;
    private JwtGatewayFilter jwtFilter;
    private InternalBlockWebFilter internalFilter;

    @BeforeEach
    void setUp() {
        signingKey = Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8));
        jwtFilter = new JwtGatewayFilter(INTERNAL_TOKEN, JWT_SECRET);
        internalFilter = new InternalBlockWebFilter();
    }

    @Test
    void publicLoginRoute_stripsSpoofedHeaders_andInjectsInternalToken() {
        MockServerHttpRequest request = MockServerHttpRequest.post("/api/v1/auth/login")
                .header("X-User-Id", "spoofed-id")
                .header("X-User-Role", "ADMIN")
                .header("X-Internal-Token", "spoofed-token")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        AtomicReference<ServerWebExchange> captured = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            captured.set(ex);
            return Mono.empty();
        };

        StepVerifier.create(jwtFilter.filter(exchange, chain)).verifyComplete();

        ServerWebExchange forwarded = captured.get();
        assertNotNull(forwarded);
        assertEquals(INTERNAL_TOKEN, forwarded.getRequest().getHeaders().getFirst("X-Internal-Token"));
        assertNull(forwarded.getRequest().getHeaders().getFirst("X-User-Id"));
        assertNull(forwarded.getRequest().getHeaders().getFirst("X-User-Role"));
    }

    @Test
    void publicWardsGetRoute_passesWithoutJwt() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/wards/ha-noi").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        AtomicBoolean called = new AtomicBoolean(false);
        GatewayFilterChain chain = ex -> {
            called.set(true);
            return Mono.empty();
        };

        StepVerifier.create(jwtFilter.filter(exchange, chain)).verifyComplete();
        assertTrue(called.get());
    }

    @Test
    void publicWardsExactPath_passesWithoutJwt() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/wards").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        AtomicBoolean called = new AtomicBoolean(false);
        GatewayFilterChain chain = ex -> {
            called.set(true);
            return Mono.empty();
        };

        StepVerifier.create(jwtFilter.filter(exchange, chain)).verifyComplete();
        assertTrue(called.get());
    }

    @Test
    void publicServiceZonesExactPath_passesWithoutJwt() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/service-zones").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        AtomicBoolean called = new AtomicBoolean(false);
        GatewayFilterChain chain = ex -> {
            called.set(true);
            return Mono.empty();
        };

        StepVerifier.create(jwtFilter.filter(exchange, chain)).verifyComplete();
        assertTrue(called.get());
    }

    @Test
    void optionsPreflight_passesWithoutJwt() {
        MockServerHttpRequest request = MockServerHttpRequest.options("/api/v1/auth/change-password").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        AtomicBoolean called = new AtomicBoolean(false);
        GatewayFilterChain chain = ex -> {
            called.set(true);
            return Mono.empty();
        };

        StepVerifier.create(jwtFilter.filter(exchange, chain)).verifyComplete();
        assertTrue(called.get());
    }

    @Test
    void protectedRoute_withoutAuthorization_returns401() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/auth/me").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        AtomicBoolean called = new AtomicBoolean(false);
        GatewayFilterChain chain = ex -> {
            called.set(true);
            return Mono.empty();
        };

        StepVerifier.create(jwtFilter.filter(exchange, chain)).verifyComplete();

        assertFalse(called.get());
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        assertJsonUtf8(exchange);
        StepVerifier.create(exchange.getResponse().getBodyAsString())
                .assertNext(body -> assertTrue(body.contains("UNAUTHORIZED")))
                .verifyComplete();
    }

    @Test
    void protectedRoute_withExpiredToken_returns401() {
        String expired = Jwts.builder()
                .subject("user-1")
                .claim("role", "ADMIN")
                .expiration(Date.from(Instant.now().minusSeconds(60)))
                .signWith(signingKey)
                .compact();

        MockServerHttpRequest request = MockServerHttpRequest.post("/api/v1/auth/change-password")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + expired)
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        StepVerifier.create(jwtFilter.filter(exchange, ex -> Mono.empty())).verifyComplete();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        assertJsonUtf8(exchange);
        StepVerifier.create(exchange.getResponse().getBodyAsString())
                .assertNext(body -> assertTrue(body.contains("TOKEN_EXPIRED")))
                .verifyComplete();
    }

    @Test
    void protectedRoute_withInvalidSignature_returns401() {
        SecretKey wrongKey = Keys.hmacShaKeyFor(
                "another-completely-different-secret-key-over-32-bytes".getBytes(StandardCharsets.UTF_8)
        );
        String forged = Jwts.builder()
                .subject("user-1")
                .claim("role", "ADMIN")
                .expiration(Date.from(Instant.now().plusSeconds(3600)))
                .signWith(wrongKey)
                .compact();

        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/auth/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + forged)
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        StepVerifier.create(jwtFilter.filter(exchange, ex -> Mono.empty())).verifyComplete();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        assertJsonUtf8(exchange);
        StepVerifier.create(exchange.getResponse().getBodyAsString())
                .assertNext(body -> assertTrue(body.contains("INVALID_TOKEN")))
                .verifyComplete();
    }

    @Test
    void protectedRoute_withValidToken_overwritesIdentityHeaders() {
        String token = Jwts.builder()
                .subject("real-user-uuid")
                .claim("role", "CUSTOMER")
                .expiration(Date.from(Instant.now().plusSeconds(3600)))
                .signWith(signingKey)
                .compact();

        MockServerHttpRequest request = MockServerHttpRequest.delete("/api/v1/privacy/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header("X-User-Id", "spoofed-admin-id")
                .header("X-User-Role", "ADMIN")
                .header("X-Internal-Token", "spoofed-token")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        AtomicReference<ServerWebExchange> captured = new AtomicReference<>();
        GatewayFilterChain chain = ex -> {
            captured.set(ex);
            return Mono.empty();
        };

        StepVerifier.create(jwtFilter.filter(exchange, chain)).verifyComplete();

        ServerWebExchange forwarded = captured.get();
        assertNotNull(forwarded);
        assertEquals("real-user-uuid", forwarded.getRequest().getHeaders().getFirst("X-User-Id"));
        assertEquals("CUSTOMER", forwarded.getRequest().getHeaders().getFirst("X-User-Role"));
        assertEquals(INTERNAL_TOKEN, forwarded.getRequest().getHeaders().getFirst("X-Internal-Token"));
    }

    @Test
    void protectedNewServiceRoutes_withoutAuthorization_return401() {
        for (String path : new String[]{
                "/api/v1/ai/chat",
                "/api/v1/catalog/services",
                "/api/v1/cart/items",
                "/api/v1/orders",
                "/api/v1/wallets/me",
                "/api/v1/payments/checkout",
                "/api/v1/vietqr/generate",
                "/api/v1/revenue/summary"
        }) {
            MockServerWebExchange exchange = MockServerWebExchange.from(MockServerHttpRequest.get(path).build());
            StepVerifier.create(jwtFilter.filter(exchange, ex -> Mono.empty())).verifyComplete();
            assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode(), "path=" + path);
        }
    }

    @Test
    void protectedAiRoute_validToken_forwardsInternalTokenAndRealIdentity() {
        String token = Jwts.builder()
                .subject("customer-uuid")
                .claim("role", "CUSTOMER")
                .expiration(Date.from(Instant.now().plusSeconds(3600)))
                .signWith(signingKey)
                .compact();

        MockServerHttpRequest request = MockServerHttpRequest.post("/api/v1/ai/chat")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header("X-User-Id", "spoofed")
                .header("X-User-Role", "ADMIN")
                .header("X-Internal-Token", "spoofed")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        AtomicReference<ServerWebExchange> captured = new AtomicReference<>();
        StepVerifier.create(jwtFilter.filter(exchange, ex -> {
            captured.set(ex);
            return Mono.empty();
        })).verifyComplete();

        assertEquals("customer-uuid", captured.get().getRequest().getHeaders().getFirst("X-User-Id"));
        assertEquals("CUSTOMER", captured.get().getRequest().getHeaders().getFirst("X-User-Role"));
        assertEquals(INTERNAL_TOKEN, captured.get().getRequest().getHeaders().getFirst("X-Internal-Token"));
    }

    @Test
    void internalPath_blockedByWebFilter_returns403Json() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/internal/users/123").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        AtomicBoolean called = new AtomicBoolean(false);
        WebFilterChain chain = ex -> {
            called.set(true);
            return Mono.empty();
        };

        StepVerifier.create(internalFilter.filter(exchange, chain)).verifyComplete();

        assertFalse(called.get());
        assertEquals(HttpStatus.FORBIDDEN, exchange.getResponse().getStatusCode());
        assertJsonUtf8(exchange);
        StepVerifier.create(exchange.getResponse().getBodyAsString())
                .assertNext(body -> assertTrue(body.contains("FORBIDDEN")))
                .verifyComplete();
    }

    @Test
    void internalExactPath_blockedByWebFilter_returns403Json() {
        MockServerHttpRequest request = MockServerHttpRequest.get("/internal").build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);

        AtomicBoolean called = new AtomicBoolean(false);
        WebFilterChain chain = ex -> {
            called.set(true);
            return Mono.empty();
        };

        StepVerifier.create(internalFilter.filter(exchange, chain)).verifyComplete();

        assertFalse(called.get());
        assertEquals(HttpStatus.FORBIDDEN, exchange.getResponse().getStatusCode());
        assertJsonUtf8(exchange);
    }

    private void assertJsonUtf8(MockServerWebExchange exchange) {
        MediaType contentType = exchange.getResponse().getHeaders().getContentType();
        assertNotNull(contentType);
        assertTrue(contentType.isCompatibleWith(MediaType.APPLICATION_JSON));
        assertEquals(StandardCharsets.UTF_8, contentType.getCharset());
    }
}
