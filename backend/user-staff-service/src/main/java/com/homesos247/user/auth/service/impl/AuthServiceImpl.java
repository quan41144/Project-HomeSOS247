package com.homesos247.user.auth.service.impl;

import com.homesos247.common.enums.Role;
import com.homesos247.user.auth.SessionConstants;
import com.homesos247.user.auth.dto.AuthDtos.*;
import com.homesos247.user.auth.entity.DeviceSession;
import com.homesos247.user.auth.entity.RefreshToken;
import com.homesos247.user.auth.entity.SessionStatus;
import com.homesos247.user.auth.entity.User;
import com.homesos247.user.auth.repository.DeviceSessionRepository;
import com.homesos247.user.auth.repository.RefreshTokenRepository;
import com.homesos247.user.auth.repository.UserRepository;
import com.homesos247.user.auth.security.JwtTokenProvider;
import com.homesos247.user.auth.service.AuthService;
import com.homesos247.user.auth.service.EmailVerificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
public class AuthServiceImpl implements AuthService {

    private static final Duration LAST_ACTIVE_TOUCH_INTERVAL = Duration.ofSeconds(60);
    private static final String DUMMY_TIMING_GUARD_PASSWORD = "homesos247-dummy-timing-guard";
    private static final List<String> ALLOWED_PLATFORMS = List.of(
            "ANDROID", "IOS", "WEB_ADMIN", "WEB_MOBILE", "DESKTOP", "UNKNOWN"
    );

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final DeviceSessionRepository deviceSessionRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final EmailVerificationService emailVerificationService;
    private final String dummyPasswordHash;

    public AuthServiceImpl(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            DeviceSessionRepository deviceSessionRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenProvider jwtTokenProvider,
            EmailVerificationService emailVerificationService) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.deviceSessionRepository = deviceSessionRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
        this.emailVerificationService = emailVerificationService;
        // Chạy dummy BCrypt khi SĐT không tồn tại để giảm lệch thời gian (timing enumeration)
        this.dummyPasswordHash = passwordEncoder.encode(DUMMY_TIMING_GUARD_PASSWORD);
    }

    @Override
    @Transactional
    public RegisterResponse register(RegisterRequest req) {
        String phone = req.phoneNumber().trim();
        String email = EmailVerificationServiceImpl.normalizeEmail(req.email());
        if (email == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Email không hợp lệ");
        }

        if (userRepository.existsByPhoneNumber(phone)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Số điện thoại đã được đăng ký");
        }
        if (userRepository.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email đã được sử dụng");
        }

        User user = User.builder()
                .phoneNumber(phone)
                .email(email)
                .passwordHash(passwordEncoder.encode(req.password()))
                .fullName(req.fullName().trim())
                .role(Role.CUSTOMER)
                .active(true)
                .mustChangePassword(false)
                .emailVerified(false)
                .build();

        user = userRepository.save(user);
        emailVerificationService.issueVerificationCode(user, email);
        return new RegisterResponse(email, true);
    }

    @Override
    public void verifyEmail(VerifyEmailRequest req) {
        // Transaction do EmailVerificationService quản lý (noRollbackFor để lưu số lần nhập sai)
        emailVerificationService.verifyEmail(req.email(), req.code());
    }

    @Override
    public void resendVerification(ResendVerificationRequest req) {
        emailVerificationService.resendVerificationCode(req.email());
    }

    @Override
    @Transactional
    public AuthResponse login(LoginRequest req, DeviceInfo device) {
        String phone = req.phoneNumber().trim();
        Optional<User> userOpt = userRepository.findByPhoneNumberForUpdate(phone);
        if (userOpt.isEmpty()) {
            // Dummy BCrypt để thời gian phản hồi tương đương tài khoản không tồn tại
            passwordEncoder.matches(req.password(), dummyPasswordHash);
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Sai số điện thoại hoặc mật khẩu");
        }
        User user = userOpt.get();

        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sai số điện thoại hoặc mật khẩu");
        }
        if (!user.isActive()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản đã bị khóa");
        }
        if (user.getRole() == Role.CUSTOMER && !user.isEmailVerified()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Vui lòng xác minh email trước khi đăng nhập (kiểm tra hộp thư hoặc gửi lại mã)");
        }
        return issueNewDeviceSessionTokenPair(user, device);
    }

    @Override
    @Transactional(noRollbackFor = ResponseStatusException.class)
    public AuthResponse refresh(RefreshRequest req) {
        Instant now = Instant.now();
        String hash = jwtTokenProvider.hashRefreshToken(req.refreshToken());

        RefreshToken stored = refreshTokenRepository.findByTokenHashWithUserForUpdate(hash)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Refresh token không hợp lệ"));

        if (stored.isRevoked()) {
            if (isReuseDetected(stored.getRevokedReason())) {
                // Dùng lại refresh token đã xoay vòng -> nghi bị đánh cắp: thu hồi mọi phiên
                User user = stored.getUser();
                revokeAllSessionsAndTokens(user.getId(), now, SessionStatus.REVOKED,
                        SessionConstants.TOKEN_REUSE_DETECTED, SessionConstants.TOKEN_REUSE_DETECTED);
                throw new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Phiên bị thu hồi do phát hiện dùng lại refresh token cũ");
            }
            // Token bị thu hồi chủ động (đăng xuất / chuyển thiết bị / đổi mật khẩu): không thu hồi phiên mới
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Phiên đăng nhập đã kết thúc");
        }
        if (stored.isExpired(now) || !stored.getUser().isActive()) {
            stored.setRevokedAt(now);
            stored.setRevokedReason(SessionConstants.ADMIN_LOCKED);
            refreshTokenRepository.save(stored);
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Refresh token hết hạn hoặc tài khoản bị khóa");
        }

        DeviceSession session = stored.getSession();
        if (session != null && !session.isActive()) {
            stored.setRevokedAt(now);
            stored.setRevokedReason(session.getRevokedReason() != null
                    ? session.getRevokedReason() : SessionConstants.REPLACED_BY_NEW_DEVICE);
            refreshTokenRepository.save(stored);
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Phiên đăng nhập đã bị đăng xuất hoặc chuyển thiết bị");
        }

        // Xoay vòng: đánh dấu token cũ đã đảo vòng (reuse detection) và cấp token mới gắn cùng phiên
        stored.setRevokedAt(now);
        stored.setRevokedReason(SessionConstants.TOKEN_ROTATED);
        refreshTokenRepository.save(stored);

        User user = stored.getUser();
        if (session == null) {
            // Token cũ trước nâng cấp chưa gắn session: tạo phiên thiết bị mới thay thế
            return issueNewDeviceSessionTokenPair(user, deviceFromSession(null));
        }
        session.setLastActiveAt(now);
        deviceSessionRepository.save(session);
        return issueRefreshTokenForSession(user, session, now);
    }

    @Override
    @Transactional
    public void logout(UUID currentUserId, UUID currentSessionId, LogoutRequest req) {
        Instant now = Instant.now();
        if (req.logoutAll()) {
            revokeAllSessionsAndTokens(currentUserId, now, SessionStatus.LOGGED_OUT,
                    SessionConstants.USER_LOGOUT_ALL, SessionConstants.USER_LOGOUT_ALL);
            return;
        }
        if (!isBlank(req.refreshToken())) {
            String hash = jwtTokenProvider.hashRefreshToken(req.refreshToken());
            Optional<RefreshToken> tokenOpt = refreshTokenRepository.findByTokenHashWithUser(hash);
            if (tokenOpt.isPresent() && tokenOpt.get().getUser().getId().equals(currentUserId)) {
                RefreshToken rt = tokenOpt.get();
                if (!rt.isRevoked()) {
                    rt.setRevokedAt(now);
                    rt.setRevokedReason(SessionConstants.USER_LOGOUT);
                    refreshTokenRepository.save(rt);
                }
                if (rt.getSession() != null) {
                    revokeSessionById(rt.getSession().getId(), currentUserId, now,
                            SessionStatus.LOGGED_OUT, SessionConstants.USER_LOGOUT);
                }
                return;
            }
        }
        if (currentSessionId != null) {
            revokeSessionById(currentSessionId, currentUserId, now,
                    SessionStatus.LOGGED_OUT, SessionConstants.USER_LOGOUT);
        }
    }

    @Override
    @Transactional
    public AuthResponse changePassword(
            UUID currentUserId, UUID currentSessionId, ChangePasswordRequest req, DeviceInfo device) {
        User user = userRepository.findById(currentUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Không tìm thấy người dùng"));

        if (!user.isActive()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản đã bị khóa");
        }
        if (!passwordEncoder.matches(req.currentPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu hiện tại không đúng");
        }
        if (passwordEncoder.matches(req.newPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu mới phải khác mật khẩu hiện tại");
        }

        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        user.setMustChangePassword(false);
        userRepository.save(user);

        // Giữ thông tin thiết bị hiện tại nếu client không gửi lại header
        DeviceInfo effectiveDevice = device;
        if ((device == null || isBlank(device.deviceId())) && currentSessionId != null) {
            effectiveDevice = deviceSessionRepository.findByIdAndUserId(currentSessionId, currentUserId)
                    .map(this::deviceFromSession)
                    .orElse(device);
        }

        Instant now = Instant.now();
        revokeAllSessionsAndTokens(user.getId(), now, SessionStatus.REVOKED,
                SessionConstants.PASSWORD_CHANGED, SessionConstants.PASSWORD_CHANGED);
        return issueNewDeviceSessionTokenPair(user, effectiveDevice);
    }

    @Override
    @Transactional(readOnly = true)
    public UserSummary getMe(UUID currentUserId) {
        User user = userRepository.findById(currentUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Không tìm thấy người dùng"));
        return toSummary(user);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DeviceSessionResponse> listDevices(UUID currentUserId, UUID currentSessionId) {
        return deviceSessionRepository.findByUserIdOrderByLastActiveAtDescCreatedAtDesc(currentUserId)
                .stream()
                .sorted((a, b) -> {
                    if (a.isActive() != b.isActive()) return a.isActive() ? -1 : 1;
                    Instant aTime = a.getLastActiveAt() != null ? a.getLastActiveAt() : a.getCreatedAt();
                    Instant bTime = b.getLastActiveAt() != null ? b.getLastActiveAt() : b.getCreatedAt();
                    if (aTime == null && bTime == null) return 0;
                    if (aTime == null) return 1;
                    if (bTime == null) return -1;
                    return bTime.compareTo(aTime);
                })
                .map(s -> toDeviceResponse(s, currentSessionId))
                .toList();
    }

    @Override
    @Transactional
    public void logoutDevice(UUID currentUserId, UUID targetSessionId) {
        DeviceSession session = deviceSessionRepository.findByIdAndUserId(targetSessionId, currentUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Không tìm thấy phiên đăng nhập của thiết bị"));
        if (!session.isActive()) {
            return;
        }
        Instant now = Instant.now();
        session.revoke(SessionStatus.LOGGED_OUT, SessionConstants.USER_LOGOUT_DEVICE, now);
        deviceSessionRepository.save(session);
        refreshTokenRepository.revokeAllActiveBySessionId(
                targetSessionId, now, SessionConstants.USER_LOGOUT_DEVICE);
        log.info("AUDIT_EVENT action=LOGOUT_DEVICE userId={} sessionId={}", currentUserId, targetSessionId);
    }

    @Override
    @Transactional
    public SessionValidationResponse validateSession(UUID sessionId, UUID userId) {
        Instant now = Instant.now();
        Optional<DeviceSession> sessionOpt = deviceSessionRepository.findByIdWithUser(sessionId);
        if (sessionOpt.isEmpty()) {
            return new SessionValidationResponse(sessionId, userId, false, null, "NOT_FOUND");
        }
        DeviceSession session = sessionOpt.get();
        if (!session.getUser().getId().equals(userId)) {
            return new SessionValidationResponse(
                    sessionId, userId, false, session.getStatus(), "USER_MISMATCH");
        }
        if (!session.getUser().isActive()) {
            if (session.isActive()) {
                session.revoke(SessionStatus.REVOKED, SessionConstants.ADMIN_LOCKED, now);
                deviceSessionRepository.save(session);
                refreshTokenRepository.revokeAllActiveByUserId(
                        userId, now, SessionConstants.ADMIN_LOCKED);
            }
            return new SessionValidationResponse(
                    sessionId, userId, false, SessionStatus.REVOKED, SessionConstants.ADMIN_LOCKED);
        }
        if (!session.isActive()) {
            String reason = session.getRevokedReason() != null
                    ? session.getRevokedReason() : session.getStatus().name();
            return new SessionValidationResponse(sessionId, userId, false, session.getStatus(), reason);
        }

        if (session.getLastActiveAt() == null
                || Duration.between(session.getLastActiveAt(), now).compareTo(LAST_ACTIVE_TOUCH_INTERVAL) >= 0) {
            session.setLastActiveAt(now);
            deviceSessionRepository.save(session);
        }
        return new SessionValidationResponse(sessionId, userId, true, SessionStatus.ACTIVE, "OK");
    }

    private AuthResponse issueNewDeviceSessionTokenPair(User user, DeviceInfo rawDevice) {
        Instant now = Instant.now();
        DeviceInfo device = normalizeDevice(rawDevice);

        // Chế độ 1 thiết bị hoạt động: thu hồi toàn bộ phiên cũ trước khi tạo phiên mới
        List<DeviceSession> activeSessions =
                deviceSessionRepository.findActiveByUserId(user.getId(), SessionStatus.ACTIVE);
        String refreshRevokedReason = SessionConstants.REPLACED_BY_NEW_DEVICE;
        if (!activeSessions.isEmpty()) {
            boolean sameDeviceReplaced = false;
            for (DeviceSession old : activeSessions) {
                if (old.getDeviceId() != null && old.getDeviceId().equalsIgnoreCase(device.deviceId())) {
                    old.revoke(SessionStatus.LOGGED_OUT, SessionConstants.RELOGIN_SAME_DEVICE, now);
                    sameDeviceReplaced = true;
                } else {
                    old.revoke(SessionStatus.REPLACED, SessionConstants.REPLACED_BY_NEW_DEVICE, now);
                }
            }
            if (sameDeviceReplaced && activeSessions.size() == 1) {
                refreshRevokedReason = SessionConstants.RELOGIN_SAME_DEVICE;
            }
            deviceSessionRepository.saveAll(activeSessions);
            deviceSessionRepository.flush();
        }
        refreshTokenRepository.revokeAllActiveByUserId(user.getId(), now, refreshRevokedReason);

        DeviceSession session = deviceSessionRepository.save(DeviceSession.builder()
                .user(user)
                .deviceId(device.deviceId())
                .deviceName(device.deviceName())
                .platform(device.platform())
                .userAgent(device.userAgent())
                .ipAddress(device.ipAddress())
                .status(SessionStatus.ACTIVE)
                .createdAt(now)
                .lastActiveAt(now)
                .build());

        if (activeSessions.stream().anyMatch(s -> s.getStatus() == SessionStatus.REPLACED)) {
            log.info("AUDIT_EVENT action=DEVICE_SESSION_REPLACED userId={} newSessionId={} deviceId={}",
                    user.getId(), session.getId(), device.deviceId());
        }
        return issueRefreshTokenForSession(user, session, now);
    }

    private AuthResponse issueRefreshTokenForSession(User user, DeviceSession session, Instant now) {
        String accessToken = jwtTokenProvider.generateAccessToken(user, session.getId());
        String rawRefreshToken = jwtTokenProvider.generateRawRefreshToken();

        refreshTokenRepository.save(RefreshToken.builder()
                .user(user)
                .session(session)
                .tokenHash(jwtTokenProvider.hashRefreshToken(rawRefreshToken))
                .expiresAt(jwtTokenProvider.computeRefreshExpiry(now))
                .build());

        return new AuthResponse(
                accessToken,
                jwtTokenProvider.accessTokenExpiresInSeconds(),
                rawRefreshToken,
                session.getId(),
                toSummary(user)
        );
    }

    private void revokeSessionById(
            UUID sessionId, UUID userId, Instant now, SessionStatus status, String reason) {
        deviceSessionRepository.findByIdAndUserId(sessionId, userId).ifPresent(session -> {
            if (session.isActive()) {
                session.revoke(status, reason, now);
                deviceSessionRepository.save(session);
            }
        });
        refreshTokenRepository.revokeAllActiveBySessionId(sessionId, now, reason);
    }

    private void revokeAllSessionsAndTokens(
            UUID userId, Instant now, SessionStatus status, String sessionReason, String tokenReason) {
        List<DeviceSession> activeSessions =
                deviceSessionRepository.findActiveByUserId(userId, SessionStatus.ACTIVE);
        if (!activeSessions.isEmpty()) {
            for (DeviceSession s : activeSessions) {
                s.revoke(status, sessionReason, now);
            }
            deviceSessionRepository.saveAll(activeSessions);
            deviceSessionRepository.flush();
        }
        refreshTokenRepository.revokeAllActiveByUserId(userId, now, tokenReason);
    }

    private boolean isReuseDetected(String revokedReason) {
        return revokedReason == null || SessionConstants.TOKEN_ROTATED.equals(revokedReason);
    }

    private DeviceSessionResponse toDeviceResponse(DeviceSession s, UUID currentSessionId) {
        return new DeviceSessionResponse(
                s.getId(),
                s.getDeviceId(),
                s.getDeviceName(),
                s.getPlatform(),
                s.getUserAgent(),
                s.getIpAddress(),
                s.isActive(),
                currentSessionId != null && currentSessionId.equals(s.getId()),
                s.getStatus().name(),
                s.getRevokedReason(),
                s.getCreatedAt(),
                s.getLastActiveAt(),
                s.getRevokedAt()
        );
    }

    private DeviceInfo deviceFromSession(DeviceSession s) {
        if (s == null) return DeviceInfo.empty();
        return new DeviceInfo(
                s.getDeviceId(), s.getDeviceName(), s.getPlatform(), s.getUserAgent(), s.getIpAddress());
    }

    private DeviceInfo normalizeDevice(DeviceInfo raw) {
        DeviceInfo d = raw != null ? raw : DeviceInfo.empty();
        String deviceId = sanitize(d.deviceId(), 128);
        if (deviceId == null) {
            deviceId = "auto-" + UUID.randomUUID();
        }
        String userAgent = sanitize(d.userAgent(), 500);
        String deviceName = sanitize(d.deviceName(), 150);
        if (deviceName == null) {
            deviceName = userAgent != null ? userAgent : "Thiết bị không xác định";
        }
        String platform = normalizePlatform(d.platform(), userAgent);
        String ip = sanitize(d.ipAddress(), 64);
        return new DeviceInfo(deviceId, deviceName, platform, userAgent, ip);
    }

    private String normalizePlatform(String rawPlatform, String userAgent) {
        if (rawPlatform != null && !rawPlatform.isBlank()) {
            String p = rawPlatform.trim().toUpperCase(Locale.ROOT).replace('-', '_');
            if (ALLOWED_PLATFORMS.contains(p)) {
                return p;
            }
        }
        if (userAgent != null) {
            String ua = userAgent.toLowerCase(Locale.ROOT);
            if (ua.contains("android")) return "ANDROID";
            if (ua.contains("iphone") || ua.contains("ipad") || ua.contains("ios")) return "IOS";
        }
        return "UNKNOWN";
    }

    private static String sanitize(String value, int maxLength) {
        if (value == null) return null;
        String cleaned = value.replaceAll("[\\p{Cntrl}]", "").trim();
        if (cleaned.isEmpty()) return null;
        return cleaned.length() > maxLength ? cleaned.substring(0, maxLength) : cleaned;
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private UserSummary toSummary(User user) {
        return new UserSummary(
                user.getId(),
                user.getPhoneNumber(),
                user.getEmail(),
                user.getFullName(),
                user.getRole(),
                user.isMustChangePassword(),
                user.isEmailVerified()
        );
    }
}
