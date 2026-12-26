package com.homesos247.gateway.filter;

import org.springframework.core.Ordered;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Route AI (bao gồm SSE /api/v1/ai/chat) không bị Nginx/proxy đệm response.
 * Gateway WebFlux trả streaming từng DataBuffer; header X-Accel-Buffering: no
 * yêu cầu Nginx tắt proxy_buffering cho luồng này.
 */
@Component
public class AiSseProxyWebFilter implements WebFilter, Ordered {

    public static final String ACCEL_BUFFERING = "X-Accel-Buffering";

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getPath().pathWithinApplication().value();
        if (path.equals("/api/v1/ai") || path.startsWith("/api/v1/ai/")) {
            HttpHeaders headers = exchange.getResponse().getHeaders();
            headers.set(ACCEL_BUFFERING, "no");
            headers.set(HttpHeaders.CACHE_CONTROL, "no-cache");
        }
        return chain.filter(exchange);
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE + 20;
    }
}
