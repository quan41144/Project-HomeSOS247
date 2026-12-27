package com.homesos247.user.audit.service;

import java.util.Map;
import java.util.UUID;

public interface AuditLogService {
    void record(
            UUID actorId,
            String actorRole,
            String action,
            String targetType,
            String targetId,
            Map<String, Object> metadata);
}
