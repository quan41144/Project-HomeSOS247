package com.homesos247.payment.service;

import com.homesos247.payment.config.PaymentProperties;
import com.homesos247.payment.exception.PaymentException;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class VietQrRateLimiterTest {

    private static final class MutableClock extends Clock {
        private Instant now;

        private MutableClock(Instant now) {
            this.now = now;
        }

        void advanceSeconds(long seconds) {
            now = now.plusSeconds(seconds);
        }

        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }

    @Test
    void blocksAfterLimitWithinOneMinuteAndRecoversAfterWindow() {
        PaymentProperties properties = new PaymentProperties();
        properties.getVietqr().setRateLimitPerMinute(3);
        MutableClock clock = new MutableClock(Instant.parse("2026-12-30T10:00:00Z"));
        VietQrRateLimiter limiter = new VietQrRateLimiter(properties, clock, new SimpleMeterRegistry());
        UUID user = UUID.randomUUID();

        assertDoesNotThrow(() -> limiter.check(user));
        assertDoesNotThrow(() -> limiter.check(user));
        clock.advanceSeconds(10);
        assertDoesNotThrow(() -> limiter.check(user));

        PaymentException ex = assertThrows(PaymentException.class, () -> limiter.check(user));
        assertEquals("RATE_LIMITED", ex.getErrorCode());
        assertEquals(429, ex.getStatus().value());

        // User khác không bị ảnh hưởng
        assertDoesNotThrow(() -> limiter.check(UUID.randomUUID()));

        // Sau khi cửa sổ 60s trôi qua, request cũ hết hiệu lực
        clock.advanceSeconds(51);
        assertDoesNotThrow(() -> limiter.check(user));
    }

    @Test
    void disabledWhenLimitIsZeroOrNegative() {
        PaymentProperties properties = new PaymentProperties();
        properties.getVietqr().setRateLimitPerMinute(0);
        VietQrRateLimiter limiter = new VietQrRateLimiter(
                properties, Clock.fixed(Instant.parse("2026-12-30T10:00:00Z"), ZoneOffset.UTC),
                new SimpleMeterRegistry());
        UUID user = UUID.randomUUID();
        for (int i = 0; i < 100; i++) {
            limiter.check(user);
        }
    }
}
