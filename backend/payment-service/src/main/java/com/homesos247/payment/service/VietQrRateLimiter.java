package com.homesos247.payment.service;

import com.homesos247.payment.config.PaymentProperties;
import com.homesos247.payment.exception.PaymentException;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Giới hạn tần suất tạo mã VietQR theo từng user (cửa sổ trượt 60 giây, in-memory).
 * Dùng cho môi trường 1 instance; khi scale nhiều instance cần thay bằng Redis/Nginx rate-limit.
 */
@Component
public class VietQrRateLimiter {

    private static final Duration WINDOW = Duration.ofSeconds(60);
    private static final int CLEANUP_THRESHOLD = 10_000;

    private final PaymentProperties properties;
    private final Clock clock;
    private final MeterRegistry meterRegistry;
    private final ConcurrentHashMap<UUID, Deque<Instant>> requestsByUser = new ConcurrentHashMap<>();

    public VietQrRateLimiter(PaymentProperties properties, Clock clock, MeterRegistry meterRegistry) {
        this.properties = properties;
        this.clock = clock;
        this.meterRegistry = meterRegistry;
    }

    public void check(UUID userId) {
        int limit = properties.getVietqr().getRateLimitPerMinute();
        if (limit <= 0) {
            return;
        }
        Instant now = clock.instant();
        Instant cutoff = now.minus(WINDOW);
        if (requestsByUser.size() > CLEANUP_THRESHOLD) {
            cleanup(cutoff);
        }
        Deque<Instant> timestamps = requestsByUser.computeIfAbsent(userId, k -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && !timestamps.peekFirst().isAfter(cutoff)) {
                timestamps.pollFirst();
            }
            if (timestamps.size() >= limit) {
                Instant oldest = timestamps.peekFirst();
                long retryAfterSeconds = oldest == null ? 60 : Math.max(1, Duration.between(now, oldest.plus(WINDOW)).toSeconds());
                meterRegistry.counter("payment_vietqr_rate_limited_total").increment();
                throw new PaymentException(
                        "RATE_LIMITED",
                        HttpStatus.TOO_MANY_REQUESTS,
                        "Bạn tạo mã VietQR quá nhanh, vui lòng thử lại sau " + retryAfterSeconds + " giây",
                        Map.of("retryAfterSeconds", retryAfterSeconds, "limitPerMinute", limit)
                );
            }
            timestamps.addLast(now);
        }
    }

    private void cleanup(Instant cutoff) {
        requestsByUser.entrySet().removeIf(entry -> {
            Deque<Instant> deque = entry.getValue();
            synchronized (deque) {
                while (!deque.isEmpty() && !deque.peekFirst().isAfter(cutoff)) {
                    deque.pollFirst();
                }
                return deque.isEmpty();
            }
        });
    }
}
