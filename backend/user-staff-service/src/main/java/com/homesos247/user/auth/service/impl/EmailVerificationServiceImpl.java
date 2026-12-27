package com.homesos247.user.auth.service.impl;

import com.homesos247.user.audit.service.AuditLogService;
import com.homesos247.user.auth.entity.EmailVerification;
import com.homesos247.user.auth.entity.User;
import com.homesos247.user.auth.repository.EmailVerificationRepository;
import com.homesos247.user.auth.repository.UserRepository;
import com.homesos247.user.auth.service.EmailVerificationSender;
import com.homesos247.user.auth.service.EmailVerificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

@Slf4j
@Service
public class EmailVerificationServiceImpl implements EmailVerificationService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();
    private static final String HMAC_ALGORITHM = "HmacSHA256";
    private static final int CODE_BOUND = 1_000_000;

    private final EmailVerificationRepository verificationRepository;
    private final UserRepository userRepository;
    private final EmailVerificationSender sender;
    private final AuditLogService auditLogService;
    private final Duration ttl;
    private final Duration resendCooldown;
    private final int maxAttempts;
    private final byte[] hmacKey;

    public EmailVerificationServiceImpl(
            EmailVerificationRepository verificationRepository,
            UserRepository userRepository,
            EmailVerificationSender sender,
            AuditLogService auditLogService,
            @Value("${app.security.jwt-secret}") String secret,
            @Value("${app.email.verification-ttl:PT10M}") Duration ttl,
            @Value("${app.email.resend-cooldown-seconds:60}") long resendCooldownSeconds,
            @Value("${app.email.max-attempts:5}") int maxAttempts) {
        if (secret == null || secret.length() < 32) {
            throw new IllegalArgumentException("JWT_SECRET must be at least 32 bytes");
        }
        this.verificationRepository = verificationRepository;
        this.userRepository = userRepository;
        this.sender = sender;
        this.auditLogService = auditLogService;
        this.ttl = ttl;
        this.resendCooldown = Duration.ofSeconds(Math.max(0, resendCooldownSeconds));
        this.maxAttempts = Math.max(1, maxAttempts);
        this.hmacKey = secret.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    @Transactional
    public void issueVerificationCode(User user, String email) {
        if (user == null || user.getId() == null) {
            throw new IllegalArgumentException("User must be persisted before issuing verification code");
        }
        String normalizedEmail = normalizeEmail(email);
        if (normalizedEmail == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email không hợp lệ");
        }
        Instant now = Instant.now();

        // Vô hiệu hóa mọi mã cũ chưa dùng để tránh tồn tại nhiều mã hiệu lực song song
        List<EmailVerification> oldCodes =
                verificationRepository.findUnconsumedByUserIdForUpdate(user.getId());
        if (oldCodes != null && !oldCodes.isEmpty()) {
            for (EmailVerification old : oldCodes) {
                if (old.getConsumedAt() == null) {
                    old.setConsumedAt(now);
                }
            }
            verificationRepository.saveAll(oldCodes);
        }

        String rawCode = generateSixDigitCode();
        EmailVerification verification = EmailVerification.builder()
                .user(user)
                .email(normalizedEmail)
                .codeHash(hmacHex(normalizedEmail, rawCode))
                .expiresAt(now.plus(ttl))
                .attempts(0)
                .maxAttempts(maxAttempts)
                .build();
        verificationRepository.save(verification);

        try {
            sender.sendVerificationCode(normalizedEmail, rawCode, ttl);
        } catch (RuntimeException ex) {
            log.error("Failed to send email verification code to={} error={}", maskEmail(normalizedEmail), ex.getClass().getSimpleName());
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE, "Không gửi được email xác minh, vui lòng thử lại sau");
        }
    }

    @Override
    @Transactional
    public void resendVerificationCode(String email) {
        String normalizedEmail = normalizeEmail(email);
        if (normalizedEmail == null) {
            return;
        }
        Optional<User> userOpt = userRepository.findByEmail(normalizedEmail);
        if (userOpt.isEmpty()) {
            return;
        }
        User user = userOpt.get();
        if (!user.isActive() || user.isEmailVerified()) {
            return;
        }
        Optional<EmailVerification> latest =
                verificationRepository.findFirstByUserIdOrderByCreatedAtDesc(user.getId());
        if (latest.isPresent() && latest.get().getCreatedAt() != null) {
            Instant nextAllowed = latest.get().getCreatedAt().plus(resendCooldown);
            if (Instant.now().isBefore(nextAllowed)) {
                long waitSeconds = Math.max(1, Duration.between(Instant.now(), nextAllowed).toSeconds());
                throw new ResponseStatusException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "Vui lòng chờ " + waitSeconds + " giây trước khi gửi lại mã xác minh");
            }
        }
        issueVerificationCode(user, normalizedEmail);
    }

    @Override
    @Transactional(noRollbackFor = ResponseStatusException.class)
    public User verifyEmail(String email, String code) {
        String normalizedEmail = normalizeEmail(email);
        String normalizedCode = code == null ? "" : code.trim();
        if (normalizedEmail == null || !normalizedCode.matches("^\\d{6}$")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mã xác minh không hợp lệ hoặc đã hết hạn");
        }

        User user = userRepository.findByEmailForUpdate(normalizedEmail)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Mã xác minh không hợp lệ hoặc đã hết hạn"));
        if (user.isEmailVerified()) {
            // Idempotent: client có thể bấm xác minh lại sau khi mạng chập chờn
            return user;
        }
        if (!user.isActive()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản đã bị khóa");
        }

        List<EmailVerification> pending =
                verificationRepository.findUnconsumedByUserIdForUpdate(user.getId());
        if (pending == null || pending.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Mã xác minh không hợp lệ hoặc đã hết hạn. Vui lòng gửi lại mã mới.");
        }
        EmailVerification verification = pending.get(0);
        Instant now = Instant.now();

        if (!normalizedEmail.equalsIgnoreCase(verification.getEmail())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Mã xác minh không hợp lệ hoặc đã hết hạn. Vui lòng gửi lại mã mới.");
        }
        if (!now.isBefore(verification.getExpiresAt())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Mã xác minh đã hết hạn. Vui lòng gửi lại mã mới.");
        }
        if (verification.getAttempts() >= verification.getMaxAttempts()) {
            throw new ResponseStatusException(
                    HttpStatus.TOO_MANY_REQUESTS,
                    "Bạn đã nhập sai mã quá " + verification.getMaxAttempts() + " lần. Vui lòng gửi lại mã mới.");
        }

        String expectedHash = hmacHex(normalizedEmail, normalizedCode);
        boolean matches = MessageDigest.isEqual(
                expectedHash.getBytes(StandardCharsets.UTF_8),
                verification.getCodeHash().getBytes(StandardCharsets.UTF_8));
        if (!matches) {
            verification.setAttempts(verification.getAttempts() + 1);
            verificationRepository.save(verification);
            int remaining = verification.getMaxAttempts() - verification.getAttempts();
            if (remaining <= 0) {
                throw new ResponseStatusException(
                        HttpStatus.TOO_MANY_REQUESTS,
                        "Bạn đã nhập sai mã quá " + verification.getMaxAttempts() + " lần. Vui lòng gửi lại mã mới.");
            }
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Mã xác minh không đúng. Còn " + remaining + " lần thử.");
        }

        verification.setConsumedAt(now);
        verificationRepository.save(verification);

        user.setEmailVerified(true);
        user.setEmailVerifiedAt(now);
        userRepository.save(user);
        auditLogService.record(
                user.getId(),
                user.getRole() != null ? user.getRole().name() : "CUSTOMER",
                "VERIFY_EMAIL",
                "USER",
                user.getId().toString(),
                Map.of("channel", "EMAIL"));
        return user;
    }

    private static String generateSixDigitCode() {
        return String.format("%06d", SECURE_RANDOM.nextInt(CODE_BOUND));
    }

    private String hmacHex(String email, String code) {
        try {
            Mac mac = Mac.getInstance(HMAC_ALGORITHM);
            mac.init(new SecretKeySpec(hmacKey, HMAC_ALGORITHM));
            byte[] digest = mac.doFinal(("email-verification:" + email + ":" + code).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception ex) {
            throw new IllegalStateException("Cannot compute email verification hash", ex);
        }
    }

    public static String normalizeEmail(String email) {
        if (email == null || email.isBlank()) return null;
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        if (normalized.length() > 255 || !normalized.contains("@")) return null;
        return normalized;
    }

    private static String maskEmail(String email) {
        if (email == null) return "***";
        int at = email.indexOf('@');
        if (at <= 1) return "***" + (at >= 0 ? email.substring(at) : "");
        return email.charAt(0) + "***" + email.substring(at);
    }
}
