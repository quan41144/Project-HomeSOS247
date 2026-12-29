package com.homesos247.gateway.filter;

import com.homesos247.gateway.client.SessionValidationClient;
import com.homesos247.gateway.client.SessionValidationClient.SessionValidationResult;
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
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class JwtGatewayFilterTest {

    private static final String INTERNAL_TOKEN = "test-internal-service-token-value";
    private static final String JWT_SECRET = "this-is-a-test-jwt-secret-key-at-least-32-bytes-long";
    private static final String USER_ID = "11111111-1111-1111-1111-111111111111";
    private static final UUID SESSION_ID = UUID.fromString("22222222-2222-2222-2222-222222222222");

    private SecretKey signingKey;
    private JwtGatewayFilter jwtFilter;
    private InternalBlockWebFilter internalFilter;

    @BeforeEach
    void setUp() {
        signingKey = Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8));
        SessionValidationClient activeClient = (sid, uid) ->
                Mono.just(SessionValidationResult.active(sid, uid));
        jwtFilter = new JwtGatewayFilter(INTERNAL_TOKEN, JWT_SECRET, activeClient);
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
                .subject(USER_ID)
                .claim("role", "ADMIN")
                .claim("sid", SESSION_ID.toString())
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
                .subject(USER_ID)
                .claim("role", "ADMIN")
                .claim("sid", SESSION_ID.toString())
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
                .subject(USER_ID)
                .claim("role", "CUSTOMER")
                .claim("sid", SESSION_ID.toString())
                .expiration(Date.from(Instant.now().plusSeconds(3600)))
                .signWith(signingKey)
                .compact();

        MockServerHttpRequest request = MockServerHttpRequest.delete("/api/v1/privacy/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .header("X-User-Id", "spoofed-admin-id")
                .header("X-User-Role", "ADMIN")
                .header("X-Internal-Token", "spoofed-token")
                .header("X-Session-Id", "spoofed-session")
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
        assertEquals(USER_ID, forwarded.getRequest().getHeaders().getFirst("X-User-Id"));
        assertEquals("CUSTOMER", forwarded.getRequest().getHeaders().getFirst("X-User-Role"));
        assertEquals(SESSION_ID.toString(), forwarded.getRequest().getHeaders().getFirst("X-Session-Id"));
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
                .subject(USER_ID)
                .claim("role", "CUSTOMER")
                .claim("sid", SESSION_ID.toString())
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

        assertEquals(USER_ID, captured.get().getRequest().getHeaders().getFirst("X-User-Id"));
        assertEquals("CUSTOMER", captured.get().getRequest().getHeaders().getFirst("X-User-Role"));
        assertEquals(INTERNAL_TOKEN, captured.get().getRequest().getHeaders().getFirst("X-Internal-Token"));
    }

    @Test
    void mustChangePasswordToken_blocksProtectedRoutesWith403() {
        String token = Jwts.builder()
                .subject(USER_ID)
                .claim("role", "STAFF")
                .claim("sid", SESSION_ID.toString())
                .claim("mustChangePassword", true)
                .expiration(Date.from(Instant.now().plusSeconds(3600)))
                .signWith(signingKey)
                .compact();

        for (String path : new String[]{
                "/api/v1/staff/me",
                "/api/v1/staff/me/shifts",
                "/api/v1/consents",
                "/api/v1/addresses",
                "/api/v1/ai/chat"
        }) {
            MockServerHttpRequest request = MockServerHttpRequest.get(path)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                    .build();
            MockServerWebExchange exchange = MockServerWebExchange.from(request);

            AtomicBoolean called = new AtomicBoolean(false);
            StepVerifier.create(jwtFilter.filter(exchange, ex -> {
                called.set(true);
                return Mono.empty();
            })).verifyComplete();

            assertFalse(called.get(), "path must be blocked before password change: " + path);
            assertEquals(HttpStatus.FORBIDDEN, exchange.getResponse().getStatusCode(), "path=" + path);
            assertJsonUtf8(exchange);
            StepVerifier.create(exchange.getResponse().getBodyAsString())
                    .assertNext(body -> assertTrue(body.contains("MUST_CHANGE_PASSWORD")))
                    .verifyComplete();
        }
    }

    @Test
    void mustChangePasswordToken_allowsChangePasswordMeAndLogout() {
        String token = Jwts.builder()
                .subject(USER_ID)
                .claim("role", "ADMIN")
                .claim("sid", SESSION_ID.toString())
                .claim("mustChangePassword", true)
                .expiration(Date.from(Instant.now().plusSeconds(3600)))
                .signWith(signingKey)
                .compact();

        MockServerHttpRequest[] allowedRequests = new MockServerHttpRequest[]{
                MockServerHttpRequest.post("/api/v1/auth/change-password")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).build(),
                MockServerHttpRequest.post("/api/v1/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).build(),
                MockServerHttpRequest.get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).build(),
                MockServerHttpRequest.get("/api/v1/auth/devices")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).build()
        };

        for (MockServerHttpRequest request : allowedRequests) {
            MockServerWebExchange exchange = MockServerWebExchange.from(request);
            AtomicReference<ServerWebExchange> captured = new AtomicReference<>();
            StepVerifier.create(jwtFilter.filter(exchange, ex -> {
                captured.set(ex);
                return Mono.empty();
            })).verifyComplete();

            assertNotNull(captured.get(), "path should be allowed: " + request.getPath());
            assertEquals(USER_ID, captured.get().getRequest().getHeaders().getFirst("X-User-Id"));
            assertEquals("ADMIN", captured.get().getRequest().getHeaders().getFirst("X-User-Role"));
        }
    }

    @Test
    void mustChangePasswordFalseToken_passesProtectedRoute() {
        String token = Jwts.builder()
                .subject(USER_ID)
                .claim("role", "STAFF")
                .claim("sid", SESSION_ID.toString())
                .claim("mustChangePassword", false)
                .expiration(Date.from(Instant.now().plusSeconds(3600)))
                .signWith(signingKey)
                .compact();
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/staff/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        AtomicReference<ServerWebExchange> captured = new AtomicReference<>();
        StepVerifier.create(jwtFilter.filter(exchange, ex -> {
            captured.set(ex);
            return Mono.empty();
        })).verifyComplete();
        assertNotNull(captured.get());
        assertEquals(USER_ID, captured.get().getRequest().getHeaders().getFirst("X-User-Id"));
        assertEquals("STAFF", captured.get().getRequest().getHeaders().getFirst("X-User-Role"));
        assertEquals(SESSION_ID.toString(), captured.get().getRequest().getHeaders().getFirst("X-Session-Id"));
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

    private String validToken(String subject, String sid, String role) {
        var builder = Jwts.builder()
                .subject(subject)
                .claim("role", role)
                .expiration(Date.from(Instant.now().plusSeconds(3600)))
                .signWith(signingKey);
        if (sid != null) {
            builder.claim("sid", sid);
        }
        return builder.compact();
    }

    @Test
    void protectedRoute_withoutSidClaim_returns401SessionRequired() {
        String token = validToken(USER_ID, null, "CUSTOMER");
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).build());

        StepVerifier.create(jwtFilter.filter(exchange, ex -> Mono.empty())).verifyComplete();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        StepVerifier.create(exchange.getResponse().getBodyAsString())
                .assertNext(body -> assertTrue(body.contains("SESSION_REQUIRED")))
                .verifyComplete();
    }

    @Test
    void protectedRoute_withNonUuidSubject_returns401InvalidTokenClaims() {
        String token = validToken("smoke-customer", SESSION_ID.toString(), "CUSTOMER");
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).build());

        StepVerifier.create(jwtFilter.filter(exchange, ex -> Mono.empty())).verifyComplete();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        StepVerifier.create(exchange.getResponse().getBodyAsString())
                .assertNext(body -> assertTrue(body.contains("INVALID_TOKEN_CLAIMS")))
                .verifyComplete();
    }

    @Test
    void protectedRoute_withReplacedSession_returns401DeviceReplaced() {
        SessionValidationClient replacedClient = (sid, uid) -> Mono.just(
                SessionValidationResult.revoked(sid, uid, "REPLACED", "REPLACED_BY_NEW_DEVICE"));
        JwtGatewayFilter filter = new JwtGatewayFilter(INTERNAL_TOKEN, JWT_SECRET, replacedClient);
        String token = validToken(USER_ID, SESSION_ID.toString(), "CUSTOMER");
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/orders")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).build());

        StepVerifier.create(filter.filter(exchange, ex -> Mono.empty())).verifyComplete();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        StepVerifier.create(exchange.getResponse().getBodyAsString())
                .assertNext(body -> assertTrue(body.contains("DEVICE_REPLACED")))
                .verifyComplete();
    }

    @Test
    void protectedRoute_withRevokedSession_returns401SessionRevoked() {
        SessionValidationClient revokedClient = (sid, uid) -> Mono.just(
                SessionValidationResult.revoked(sid, uid, "LOGGED_OUT", "USER_LOGOUT"));
        JwtGatewayFilter filter = new JwtGatewayFilter(INTERNAL_TOKEN, JWT_SECRET, revokedClient);
        String token = validToken(USER_ID, SESSION_ID.toString(), "CUSTOMER");
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).build());

        StepVerifier.create(filter.filter(exchange, ex -> Mono.empty())).verifyComplete();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        StepVerifier.create(exchange.getResponse().getBodyAsString())
                .assertNext(body -> assertTrue(body.contains("SESSION_REVOKED")))
                .verifyComplete();
    }

    @Test
    void protectedRoute_withUnknownSession_returns401SessionInvalid() {
        SessionValidationClient unknownClient = (sid, uid) -> Mono.just(
                new SessionValidationResult(true, sid, uid, false, null, "NOT_FOUND"));
        JwtGatewayFilter filter = new JwtGatewayFilter(INTERNAL_TOKEN, JWT_SECRET, unknownClient);
        String token = validToken(USER_ID, SESSION_ID.toString(), "CUSTOMER");
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).build());

        StepVerifier.create(filter.filter(exchange, ex -> Mono.empty())).verifyComplete();

        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
        StepVerifier.create(exchange.getResponse().getBodyAsString())
                .assertNext(body -> assertTrue(body.contains("SESSION_INVALID")))
                .verifyComplete();
    }

    @Test
    void protectedRoute_whenSessionServiceUnavailable_returns503() {
        SessionValidationClient unavailableClient = (sid, uid) -> Mono.just(
                SessionValidationResult.unreachable());
        JwtGatewayFilter filter = new JwtGatewayFilter(INTERNAL_TOKEN, JWT_SECRET, unavailableClient);
        String token = validToken(USER_ID, SESSION_ID.toString(), "CUSTOMER");
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token).build());

        StepVerifier.create(filter.filter(exchange, ex -> Mono.empty())).verifyComplete();

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exchange.getResponse().getStatusCode());
        StepVerifier.create(exchange.getResponse().getBodyAsString())
                .assertNext(body -> assertTrue(body.contains("SESSION_CHECK_UNAVAILABLE")))
                .verifyComplete();
    }

    @Test
    void publicAuthPostRoutes_skipSessionValidation() {
        SessionValidationClient mustNotBeCalled = (sid, uid) -> {
            throw new AssertionError("Public auth route must not validate device session");
        };
        JwtGatewayFilter filter = new JwtGatewayFilter(INTERNAL_TOKEN, JWT_SECRET, mustNotBeCalled);

        for (String path : new String[]{
                "/api/v1/auth/login",
                "/api/v1/auth/register",
                "/api/v1/auth/verify-email",
                "/api/v1/auth/resend-verification",
                "/api/v1/auth/refresh"}) {
            MockServerWebExchange exchange = MockServerWebExchange.from(
                    MockServerHttpRequest.post(path).build());
            AtomicBoolean called = new AtomicBoolean(false);
            StepVerifier.create(filter.filter(exchange, ex -> {
                called.set(true);
                return Mono.empty();
            })).verifyComplete();
            assertTrue(called.get(), "path=" + path);
        }
    }

    @Test
    void publicWebhookPostRoute_skipsJwtAndStripsSpoofedIdentityHeaders() {
        SessionValidationClient mustNotBeCalled = (sid, uid) -> {
            throw new AssertionError("Public webhook route must not validate device session");
        };
        JwtGatewayFilter filter = new JwtGatewayFilter(INTERNAL_TOKEN, JWT_SECRET, mustNotBeCalled);

        MockServerHttpRequest request = MockServerHttpRequest.post("/api/v1/webhooks/sepay")
                .header("X-User-Id", "spoofed-id")
                .header("X-User-Role", "ADMIN")
                .header("X-Internal-Token", "spoofed-token")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        AtomicReference<ServerWebExchange> captured = new AtomicReference<>();

        StepVerifier.create(filter.filter(exchange, ex -> {
            captured.set(ex);
            return Mono.empty();
        })).verifyComplete();

        assertNotNull(captured.get());
        assertEquals(INTERNAL_TOKEN, captured.get().getRequest().getHeaders().getFirst("X-Internal-Token"));
        assertNull(captured.get().getRequest().getHeaders().getFirst("X-User-Id"));
        assertNull(captured.get().getRequest().getHeaders().getFirst("X-User-Role"));
    }

    @Test
    void webhookGetRoute_stillRequiresJwt() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/webhooks/sepay").build());
        AtomicBoolean called = new AtomicBoolean(false);
        StepVerifier.create(jwtFilter.filter(exchange, ex -> {
            called.set(true);
            return Mono.empty();
        })).verifyComplete();

        assertFalse(called.get());
        assertEquals(HttpStatus.UNAUTHORIZED, exchange.getResponse().getStatusCode());
    }

    private void assertJsonUtf8(MockServerWebExchange exchange) {
        MediaType contentType = exchange.getResponse().getHeaders().getContentType();
        assertNotNull(contentType);
        assertTrue(contentType.isCompatibleWith(MediaType.APPLICATION_JSON));
        assertEquals(StandardCharsets.UTF_8, contentType.getCharset());
    }
}
