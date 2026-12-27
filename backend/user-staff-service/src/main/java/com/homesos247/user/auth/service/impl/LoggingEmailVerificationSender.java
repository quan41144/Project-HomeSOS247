package com.homesos247.user.auth.service.impl;

import com.homesos247.user.auth.service.EmailVerificationSender;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Provider mặc định cho local/dev (EMAIL_PROVIDER=log): mã xác minh chỉ được ghi log để lập trình viên test.
 * KHÔNG dùng cho staging/production — phải đặt EMAIL_PROVIDER=smtp.
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "app.email", name = "provider", havingValue = "log", matchIfMissing = true)
public class LoggingEmailVerificationSender implements EmailVerificationSender {

    @Override
    public void sendVerificationCode(String email, String code, Duration ttl) {
        log.info("EMAIL_VERIFICATION_CODE to={} code={} expiresInSeconds={}",
                maskEmail(email), code, ttl.toSeconds());
    }

    private static String maskEmail(String email) {
        if (email == null || email.isBlank()) return "***";
        int at = email.indexOf('@');
        if (at <= 1) return "***" + (at >= 0 ? email.substring(at) : "");
        return email.charAt(0) + "***" + email.substring(at);
    }
}
