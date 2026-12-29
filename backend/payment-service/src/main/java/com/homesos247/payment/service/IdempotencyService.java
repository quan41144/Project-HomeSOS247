package com.homesos247.payment.service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.homesos247.payment.config.PaymentProperties;
import com.homesos247.payment.domain.entity.IdempotencyKey;
import com.homesos247.payment.domain.enums.PaymentTypes.IdempotencyStatus;
import com.homesos247.payment.exception.PaymentException;
import com.homesos247.payment.repository.IdempotencyKeyRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Idempotency chuẩn Stripe-style:
 * - claim IN_PROGRESS trong transaction riêng (REQUIRES_NEW) để 2 request đồng thời cùng key
 *   không cùng bước vào nghiệp vụ;
 * - cùng key + cùng hash payload => replay response DONE;
 * - cùng key + khác payload => 409 IDEMPOTENCY_CONFLICT;
 * - lỗi nghiệp vụ => dọn dòng IN_PROGRESS để client retry được;
 * - TTL + job dọn key hết hạn.
 */
@Service
public class IdempotencyService {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyService.class);

    private final IdempotencyKeyRepository repository;
    private final ObjectMapper objectMapper;
    private final PaymentProperties properties;
    private final Clock clock;
    private final TransactionTemplate requiresNewTx;
    private final TransactionTemplate tx;

    public IdempotencyService(
            IdempotencyKeyRepository repository,
            ObjectMapper objectMapper,
            PaymentProperties properties,
            Clock clock,
            PlatformTransactionManager transactionManager
    ) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.clock = clock;
        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.tx = new TransactionTemplate(transactionManager);
    }

    public record IdempotentResult<T>(T value, boolean replayed) {
    }

    private record ClaimResult(boolean claimed, IdempotencyKey replayRow) {
        static ClaimResult ofClaimed() {
            return new ClaimResult(true, null);
        }

        static ClaimResult ofInProgress() {
            return new ClaimResult(false, null);
        }

        static ClaimResult ofReplay(IdempotencyKey row) {
            return new ClaimResult(false, row);
        }
    }

    public <T> IdempotentResult<T> execute(
            String scope,
            String idempotencyKey,
            Object requestPayload,
            Class<T> responseType,
            Supplier<T> action
    ) {
        String key = normalizeKey(idempotencyKey);
        String requestHash = sha256Hex(toJson(requestPayload));
        long waitDeadline = System.currentTimeMillis() + properties.getIdempotency().getInProgressWaitMillis();

        while (true) {
            ClaimResult claim = claim(scope, key, requestHash);
            if (claim.replayRow() != null) {
                return new IdempotentResult<>(fromJson(claim.replayRow().getResponseBody(), responseType), true);
            }
            if (claim.claimed()) {
                break;
            }
            if (System.currentTimeMillis() >= waitDeadline) {
                throw PaymentException.conflict(
                        "IDEMPOTENCY_IN_PROGRESS",
                        "Yêu cầu cùng Idempotency-Key đang được xử lý, vui lòng thử lại",
                        Map.of("idempotencyKey", key)
                );
            }
            sleepQuietly(50L);
        }

        try {
            T result = tx.execute(status -> {
                T value = action.get();
                String responseJson = toJson(value);
                repository.markDone(scope, key, IdempotencyStatus.DONE, 200, responseJson);
                return value;
            });
            return new IdempotentResult<>(result, false);
        } catch (RuntimeException ex) {
            cleanupInProgress(scope, key);
            throw ex;
        }
    }

    public Optional<String> findReplayBody(String scope, String idempotencyKey) {
        return repository.findByScopeAndIdempotencyKey(scope, normalizeKey(idempotencyKey))
                .filter(row -> row.getStatus() == IdempotencyStatus.DONE)
                .map(IdempotencyKey::getResponseBody);
    }

    public Optional<Object> findReplayValue(String scope, String idempotencyKey) {
        return findReplayBody(scope, idempotencyKey).map(body -> {
            try {
                return objectMapper.readValue(body, Object.class);
            } catch (JacksonException ex) {
                throw new IllegalStateException("Không thể đọc response idempotency", ex);
            }
        });
    }

    private ClaimResult claim(String scope, String key, String requestHash) {
        try {
            return requiresNewTx.execute(status -> {
                Instant now = clock.instant();
                Optional<IdempotencyKey> existingOpt = repository.findByScopeAndIdempotencyKey(scope, key);
                if (existingOpt.isPresent()) {
                    IdempotencyKey existing = existingOpt.get();
                    if (existing.getExpiresAt().isBefore(now)) {
                        repository.delete(existing);
                        repository.flush();
                    } else {
                        if (!existing.getRequestHash().equals(requestHash)) {
                            throw PaymentException.conflict(
                                    "IDEMPOTENCY_CONFLICT",
                                    "Idempotency-Key đã được sử dụng với payload khác",
                                    Map.of("idempotencyKey", key)
                            );
                        }
                        if (existing.getStatus() == IdempotencyStatus.DONE) {
                            return ClaimResult.ofReplay(existing);
                        }
                        return ClaimResult.ofInProgress();
                    }
                }

                IdempotencyKey row = new IdempotencyKey();
                row.setScope(scope);
                row.setIdempotencyKey(key);
                row.setRequestHash(requestHash);
                row.setStatus(IdempotencyStatus.IN_PROGRESS);
                row.setCreatedAt(now);
                row.setExpiresAt(now.plus(Duration.ofHours(properties.getIdempotency().getTtlHours())));
                repository.saveAndFlush(row);
                return ClaimResult.ofClaimed();
            });
        } catch (DataIntegrityViolationException ex) {
            // Request đồng thời khác vừa insert cùng (scope, key) -> vòng lặp đọc lại trạng thái
            return ClaimResult.ofInProgress();
        }
    }

    private void cleanupInProgress(String scope, String key) {
        try {
            requiresNewTx.executeWithoutResult(status -> repository.findByScopeAndIdempotencyKey(scope, key)
                    .ifPresent(row -> {
                        if (row.getStatus() == IdempotencyStatus.IN_PROGRESS) {
                            repository.delete(row);
                            repository.flush();
                        }
                    }));
        } catch (RuntimeException cleanupEx) {
            log.warn("Không thể dọn idempotency IN_PROGRESS scope={} key={}: {}", scope, key, cleanupEx.getMessage());
        }
    }

    @Scheduled(fixedDelayString = "PT1H")
    public int purgeExpired() {
        Integer deleted = requiresNewTx.execute(status -> repository.deleteExpired(clock.instant()));
        int count = deleted == null ? 0 : deleted;
        if (count > 0) {
            log.info("Đã dọn {} idempotency key hết hạn", count);
        }
        return count;
    }

    public static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private String normalizeKey(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw PaymentException.badRequest("IDEMPOTENCY_KEY_REQUIRED", "Thiếu header Idempotency-Key");
        }
        String key = idempotencyKey.trim();
        if (key.length() > 120) {
            throw PaymentException.badRequest("IDEMPOTENCY_KEY_TOO_LONG", "Idempotency-Key tối đa 120 ký tự");
        }
        return key;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Không thể serialize payload idempotency", ex);
        }
    }

    private <T> T fromJson(String json, Class<T> type) {
        try {
            return objectMapper.readValue(json, type);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Không thể deserialize response idempotency", ex);
        }
    }

    private void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting idempotency key", ex);
        }
    }
}
