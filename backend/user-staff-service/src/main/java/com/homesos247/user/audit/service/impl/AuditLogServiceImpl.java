package com.homesos247.user.audit.service.impl;

import com.homesos247.user.audit.entity.AuditLog;
import com.homesos247.user.audit.repository.AuditLogRepository;
import com.homesos247.user.audit.service.AuditLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Ghi audit_logs bất biến (append-only) trong CÙNG transaction với thao tác nghiệp vụ nhạy cảm.
 * Tuyệt đối không đưa PII/CCCD/mật khẩu/token vào metadata.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditLogServiceImpl implements AuditLogService {

    private final AuditLogRepository auditLogRepository;

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(
            UUID actorId,
            String actorRole,
            String action,
            String targetType,
            String targetId,
            Map<String, Object> metadata) {
        AuditLog entry = AuditLog.builder()
                .actorId(actorId)
                .actorRole(actorRole)
                .action(action)
                .targetType(targetType)
                .targetId(targetId)
                .metadata(metadata == null ? Map.of() : metadata)
                .createdAt(Instant.now())
                .build();
        auditLogRepository.save(entry);
        log.warn("AUDIT_EVENT action={} actorId={} actorRole={} targetType={} targetId={}",
                action, actorId, actorRole, targetType, targetId);
    }
}
