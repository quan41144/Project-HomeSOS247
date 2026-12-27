package com.homesos247.gateway.filter;

import com.homesos247.gateway.config.CorsConfig;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class GatewayWebFiltersTest {

    @Test
    void traceId_reusesValidIncomingAndPropagatesDownstream() {
        TraceIdWebFilter filter = new TraceIdWebFilter();
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/catalog/services")
                .header("X-Trace-Id", "trace_abc-12345678")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        AtomicReference<ServerWebExchange> captured = new AtomicReference<>();
        WebFilterChain chain = ex -> {
            captured.set(ex);
            return Mono.empty();
        };

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        assertEquals("trace_abc-12345678", captured.get().getRequest().getHeaders().getFirst("X-Trace-Id"));
        assertEquals("trace_abc-12345678", exchange.getResponse().getHeaders().getFirst("X-Trace-Id"));
    }

    @Test
    void traceId_replacesInvalidOrSpoofedValue() {
        TraceIdWebFilter filter = new TraceIdWebFilter();
        MockServerHttpRequest request = MockServerHttpRequest.get("/api/v1/auth/me")
                .header("X-Trace-Id", "invalid trace id with spaces")
                .build();
        MockServerWebExchange exchange = MockServerWebExchange.from(request);
        AtomicReference<ServerWebExchange> captured = new AtomicReference<>();
        WebFilterChain chain = ex -> {
            captured.set(ex);
            return Mono.empty();
        };

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        String generated = captured.get().getRequest().getHeaders().getFirst("X-Trace-Id");
        assertNotNull(generated);
        assertTrue(generated.matches("[0-9a-f]{32}"));
        assertEquals(generated, exchange.getResponse().getHeaders().getFirst("X-Trace-Id"));
    }

    @Test
    void aiPath_setsNoBufferingHeaders() {
        AiSseProxyWebFilter filter = new AiSseProxyWebFilter();
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.post("/api/v1/ai/chat").build());
        AtomicBoolean called = new AtomicBoolean(false);
        WebFilterChain chain = ex -> {
            called.set(true);
            return Mono.empty();
        };

        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        assertTrue(called.get());
        assertEquals("no", exchange.getResponse().getHeaders().getFirst("X-Accel-Buffering"));
        assertEquals("no-cache", exchange.getResponse().getHeaders().getFirst(HttpHeaders.CACHE_CONTROL));
    }

    @Test
    void nonAiPath_doesNotForceSseHeaders() {
        AiSseProxyWebFilter filter = new AiSseProxyWebFilter();
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/v1/auth/me").build());

        StepVerifier.create(filter.filter(exchange, ex -> Mono.empty())).verifyComplete();

        assertNull(exchange.getResponse().getHeaders().getFirst("X-Accel-Buffering"));
    }

    @Test
    void corsPreflight_allowsConfiguredCapacitorOriginAndRejectsUnknown() {
        CorsWebFilter cors = new CorsConfig().corsWebFilter(
                "http://localhost:5173,http://localhost:5174,capacitor://localhost,https://localhost");

        MockServerHttpRequest allowed = MockServerHttpRequest.options("http://localhost:8080/api/v1/auth/login")
                .header(HttpHeaders.ORIGIN, "capacitor://localhost")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS,
                        "authorization,content-type,x-device-id,x-device-name,x-device-platform")
                .build();
        MockServerWebExchange allowedExchange = MockServerWebExchange.from(allowed);
        StepVerifier.create(cors.filter(allowedExchange, ex -> Mono.empty())).verifyComplete();
        assertEquals("capacitor://localhost",
                allowedExchange.getResponse().getHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
        assertTrue(allowedExchange.getResponse().getHeaders()
                .getAccessControlAllowMethods().contains(HttpMethod.POST));
        String allowHeaders = allowedExchange.getResponse().getHeaders()
                .getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS);
        assertNotNull(allowHeaders);
        assertTrue(allowHeaders.toLowerCase().contains("x-device-id"));
        assertTrue(allowHeaders.toLowerCase().contains("x-device-platform"));
        assertNotEquals(HttpStatus.FORBIDDEN, allowedExchange.getResponse().getStatusCode());

        MockServerHttpRequest disallowed = MockServerHttpRequest.options("http://localhost:8080/api/v1/auth/login")
                .header(HttpHeaders.ORIGIN, "https://evil.example")
                .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                .build();
        MockServerWebExchange disallowedExchange = MockServerWebExchange.from(disallowed);
        StepVerifier.create(cors.filter(disallowedExchange, ex -> Mono.empty())).verifyComplete();
        assertNull(disallowedExchange.getResponse().getHeaders().getFirst(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));
        assertEquals(HttpStatus.FORBIDDEN, disallowedExchange.getResponse().getStatusCode());
    }

    @Test
    void corsConfig_rejectsWildcardOrigin() {
        CorsConfig config = new CorsConfig();
        assertThrows(IllegalStateException.class, () -> config.corsWebFilter("*"));
        assertThrows(IllegalStateException.class, () -> config.corsWebFilter("http://localhost:5173,*"));
    }
}
