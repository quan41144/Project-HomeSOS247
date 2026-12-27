package com.homesos247.user.auth.service;

import java.time.Duration;

/** Gửi mã xác minh email (log ở dev/mock hoặc SMTP thật ở staging/production). */
public interface EmailVerificationSender {
    void sendVerificationCode(String email, String code, Duration ttl);
}
