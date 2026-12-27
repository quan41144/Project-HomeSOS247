package com.homesos247.gateway.client;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.util.UUID;

/**
 * Gọi nội bộ user-staff-service để xác thực phiên đăng nhập theo thời gian thực.
 * Khi thiết bị khác đăng nhập (phiên cũ bị REPLACED) hoặc bị đăng xuất / khóa tài khoản,
 * mọi request tiếp theo từ thiết bị cũ sẽ bị chặn ngay tại Gateway.
 */
@Component
public class HttpSessionValidationClient implements SessionValidationClient {

    private static final Logger log = LoggerFactory.getLogger(HttpSessionValidationClient.class);
    private static final String HEADER_INTERNAL_TOKEN = "X-Internal-Token";

    private final WebClient webClient;
    private final String internalServiceToken;

    public HttpSessionValidationClient(
            @Value("${app.session.service-url:http://localhost:8081}") String userStaffServiceUrl,
            @Value("${app.internal-service-token}") String internalServiceToken) {
        this.webClient = WebClient.builder()
                .baseUrl(userStaffServiceUrl)
                .build();
        this.internalServiceToken = internalServiceToken;
    }

    @Override
    public Mono<SessionValidationResult> validate(UUID sessionId, UUID userId) {
        return webClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/internal/auth/sessions/{sessionId}/validate")
                        .queryParam("userId", userId)
                        .build(sessionId))
                .header(HEADER_INTERNAL_TOKEN, internalServiceToken)
                .retrieve()
                .bodyToMono(SessionValidationEnvelope.class)
                .timeout(Duration.ofSeconds(3))
                .map(env -> {
                    SessionValidationPayload payload = env != null ? env.data() : null;
                    if (env == null || !env.success() || payload == null) {
                        return SessionValidationResult.unreachable();
                    }
                    if (payload.active()
                            && sessionId.equals(payload.sessionId())
                            && userId.equals(payload.userId())) {
                        return SessionValidationResult.active(sessionId, userId);
                    }
                    return SessionValidationResult.revoked(
                            sessionId, userId, payload.status(), payload.reason());
                })
                .onErrorResume(ex -> {
                    log.warn("Session validation failed for session {}: {}", sessionId, ex.getMessage());
                    return Mono.just(SessionValidationResult.unreachable());
                })
                .defaultIfEmpty(SessionValidationResult.unreachable());
    }

    private record SessionValidationEnvelope(
            boolean success,
            String message,
            String errorCode,
            SessionValidationPayload data,
            Object timestamp
    ) {}

    private record SessionValidationPayload(
            UUID sessionId,
            UUID userId,
            boolean active,
            String status,
            String reason
    ) {}
}
