package com.homesos247.gateway.filter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.List;

@Component
public class JwtGatewayFilter implements GlobalFilter, Ordered {

    private static final String HEADER_INTERNAL_TOKEN = "X-Internal-Token";
    private static final String HEADER_USER_ID = "X-User-Id";
    private static final String HEADER_USER_ROLE = "X-User-Role";

    private static final MediaType JSON_UTF8 = new MediaType("application", "json", StandardCharsets.UTF_8);
    private static final AntPathMatcher PATH_MATCHER = new AntPathMatcher();

    private static final List<String> PUBLIC_POST_PATHS = List.of(
            "/api/v1/auth/login",
            "/api/v1/auth/register",
            "/api/v1/auth/refresh"
    );

    private static final List<String> PUBLIC_GET_PATHS = List.of(
            "/api/v1/wards/**",
            "/api/v1/service-zones/**"
    );

    private final String internalServiceToken;
    private final SecretKey jwtKey;

    public JwtGatewayFilter(
            @Value("${app.internal-service-token}") String internalServiceToken,
            @Value("${app.jwt.secret}") String jwtSecret
    ) {
        if (internalServiceToken == null || internalServiceToken.isBlank()) {
            throw new IllegalStateException("INTERNAL_SERVICE_TOKEN is required");
        }
        if (jwtSecret == null || jwtSecret.isBlank()) {
            throw new IllegalStateException("JWT_SECRET is required");
        }
        this.internalServiceToken = internalServiceToken;
        this.jwtKey = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getPath().pathWithinApplication().value();
        HttpMethod method = request.getMethod();

        if (HttpMethod.OPTIONS.equals(method) || isPublicRoute(method, path)) {
            ServerHttpRequest mutated = request.mutate()
                    .headers(headers -> {
                        stripInternalHeaders(headers);
                        headers.set(HEADER_INTERNAL_TOKEN, internalServiceToken);
                    })
                    .build();
            return chain.filter(exchange.mutate().request(mutated).build());
        }

        String authHeader = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            return writeError(exchange.getResponse(), HttpStatus.UNAUTHORIZED,
                    "UNAUTHORIZED", "Missing or invalid Authorization header");
        }

        String token = authHeader.substring(7).trim();
        if (token.isEmpty()) {
            return writeError(exchange.getResponse(), HttpStatus.UNAUTHORIZED,
                    "INVALID_TOKEN", "Invalid access token");
        }

        Claims claims;
        try {
            claims = Jwts.parser()
                    .verifyWith(jwtKey)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (ExpiredJwtException ex) {
            return writeError(exchange.getResponse(), HttpStatus.UNAUTHORIZED,
                    "TOKEN_EXPIRED", "Access token has expired");
        } catch (JwtException | IllegalArgumentException ex) {
            return writeError(exchange.getResponse(), HttpStatus.UNAUTHORIZED,
                    "INVALID_TOKEN", "Invalid access token");
        }

        String userId = claims.getSubject();
        String role = claims.get("role", String.class);
        if (userId == null || userId.isBlank() || role == null || role.isBlank()) {
            return writeError(exchange.getResponse(), HttpStatus.UNAUTHORIZED,
                    "INVALID_TOKEN_CLAIMS", "Token missing required user claims");
        }

        // Tùy chọn về sau: nếu muốn ép mustChangePassword ở tầng server, kiểm tra
        // Boolean.TRUE.equals(claims.get("mustChangePassword", Boolean.class))
        // và chỉ cho qua /api/v1/auth/change-password, /api/v1/auth/me, /api/v1/auth/logout.

        ServerHttpRequest mutated = request.mutate()
                .headers(headers -> {
                    stripInternalHeaders(headers);
                    headers.set(HEADER_INTERNAL_TOKEN, internalServiceToken);
                    headers.set(HEADER_USER_ID, userId.trim());
                    headers.set(HEADER_USER_ROLE, role.trim());
                })
                .build();

        return chain.filter(exchange.mutate().request(mutated).build());
    }

    private boolean isPublicRoute(HttpMethod method, String path) {
        if (HttpMethod.POST.equals(method)) {
            return PUBLIC_POST_PATHS.stream().anyMatch(p -> PATH_MATCHER.match(p, path));
        }
        if (HttpMethod.GET.equals(method)) {
            return PUBLIC_GET_PATHS.stream().anyMatch(p -> PATH_MATCHER.match(p, path));
        }
        return false;
    }

    private void stripInternalHeaders(HttpHeaders headers) {
        headers.remove(HEADER_INTERNAL_TOKEN);
        headers.remove(HEADER_USER_ID);
        headers.remove(HEADER_USER_ROLE);
    }

    private Mono<Void> writeError(ServerHttpResponse response, HttpStatus status, String errorCode, String message) {
        response.setStatusCode(status);
        response.getHeaders().setContentType(JSON_UTF8);
        String body = String.format(
                "{\"success\":false,\"errorCode\":\"%s\",\"message\":\"%s\"}",
                errorCode, message
        );
        DataBuffer buffer = response.bufferFactory().wrap(body.getBytes(StandardCharsets.UTF_8));
        return response.writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        return -100;
    }
}
