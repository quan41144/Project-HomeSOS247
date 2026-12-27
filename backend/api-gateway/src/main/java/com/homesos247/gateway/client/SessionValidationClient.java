package com.homesos247.gateway.client;

import reactor.core.publisher.Mono;

import java.util.UUID;

public interface SessionValidationClient {

    Mono<SessionValidationResult> validate(UUID sessionId, UUID userId);

    record SessionValidationResult(
            boolean reachable,
            UUID sessionId,
            UUID userId,
            boolean active,
            String status,
            String reason
    ) {
        public static SessionValidationResult unreachable() {
            return new SessionValidationResult(false, null, null, false, null, "UNAVAILABLE");
        }

        public static SessionValidationResult active(UUID sessionId, UUID userId) {
            return new SessionValidationResult(true, sessionId, userId, true, "ACTIVE", "OK");
        }

        public static SessionValidationResult revoked(
                UUID sessionId, UUID userId, String status, String reason) {
            return new SessionValidationResult(true, sessionId, userId, false, status, reason);
        }
    }
}
