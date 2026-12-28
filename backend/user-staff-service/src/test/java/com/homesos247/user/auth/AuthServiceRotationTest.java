package com.homesos247.user.auth;

import com.homesos247.common.enums.Role;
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
import com.homesos247.user.auth.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceRotationTest {

    @Mock private UserRepository userRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private DeviceSessionRepository deviceSessionRepository;
    @Mock private EmailVerificationService emailVerificationService;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private JwtTokenProvider jwtTokenProvider;
    private AuthService authService;
    private User activeUser;

    @BeforeEach
    void setup() {
        jwtTokenProvider = new JwtTokenProvider(
                "unit_test_jwt_secret_key_must_be_at_least_32_bytes_long",
                Duration.ofMinutes(10),
                Duration.ofDays(3)
        );
        authService = new AuthServiceImpl(
                userRepository, refreshTokenRepository, deviceSessionRepository,
                passwordEncoder, jwtTokenProvider, emailVerificationService);

        activeUser = User.builder()
                .id(UUID.randomUUID())
                .phoneNumber("0912345678")
                .email("customer@example.com")
                .fullName("Nguyễn Văn A")
                .passwordHash(passwordEncoder.encode("OldPass@123"))
                .role(Role.CUSTOMER)
                .active(true)
                .emailVerified(true)
                .mustChangePassword(true)
                .build();
    }

    private DeviceSession activeSession(UUID id, String deviceId) {
        return DeviceSession.builder()
                .id(id)
                .user(activeUser)
                .deviceId(deviceId)
                .deviceName("Test Device")
                .platform("ANDROID")
                .status(SessionStatus.ACTIVE)
                .createdAt(Instant.now().minusSeconds(120))
                .lastActiveAt(Instant.now().minusSeconds(120))
                .build();
    }

    private void stubNewSessionSave() {
        when(deviceSessionRepository.save(any(DeviceSession.class))).thenAnswer(inv -> {
            DeviceSession s = inv.getArgument(0);
            if (s.getId() == null) {
                s.setId(UUID.randomUUID());
            }
            return s;
        });
    }

    @Test
    void refresh_rotatesTokenAndKeepsSameSession() {
        String rawOld = jwtTokenProvider.generateRawRefreshToken();
        String hashOld = jwtTokenProvider.hashRefreshToken(rawOld);
        DeviceSession session = activeSession(UUID.randomUUID(), "device-1");

        RefreshToken stored = RefreshToken.builder()
                .id(UUID.randomUUID())
                .user(activeUser)
                .session(session)
                .tokenHash(hashOld)
                .expiresAt(Instant.now().plus(Duration.ofDays(3)))
                .build();

        when(refreshTokenRepository.findByTokenHashWithUserForUpdate(hashOld)).thenReturn(Optional.of(stored));
        when(refreshTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(deviceSessionRepository.save(any(DeviceSession.class))).thenAnswer(inv -> inv.getArgument(0));

        AuthResponse resp = authService.refresh(new RefreshRequest(rawOld));

        assertThat(stored.isRevoked()).isTrue();
        assertThat(stored.getRevokedReason()).isEqualTo(SessionConstants.TOKEN_ROTATED);
        assertThat(resp.refreshToken()).isNotBlank().isNotEqualTo(rawOld);
        assertThat(resp.accessToken()).isNotBlank();
        assertThat(resp.sessionId()).isEqualTo(session.getId());
        assertThat(session.getLastActiveAt()).isAfter(Instant.now().minusSeconds(5));
        verify(refreshTokenRepository, times(2)).save(any(RefreshToken.class));
        verify(deviceSessionRepository).save(session);
    }

    @Test
    void refresh_reusingRevokedToken_revokesAllUserSessionsAndThrows401() {
        String rawReused = jwtTokenProvider.generateRawRefreshToken();
        String hashReused = jwtTokenProvider.hashRefreshToken(rawReused);
        DeviceSession existing = activeSession(UUID.randomUUID(), "device-1");

        RefreshToken alreadyRevoked = RefreshToken.builder()
                .id(UUID.randomUUID())
                .user(activeUser)
                .session(existing)
                .tokenHash(hashReused)
                .expiresAt(Instant.now().plus(Duration.ofDays(3)))
                .revokedAt(Instant.now().minusSeconds(60))
                .revokedReason(SessionConstants.TOKEN_ROTATED)
                .build();

        when(refreshTokenRepository.findByTokenHashWithUserForUpdate(hashReused))
                .thenReturn(Optional.of(alreadyRevoked));
        when(deviceSessionRepository.findActiveByUserId(activeUser.getId(), SessionStatus.ACTIVE))
                .thenReturn(List.of(existing));

        assertThatThrownBy(() -> authService.refresh(new RefreshRequest(rawReused)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        assertThat(existing.getStatus()).isEqualTo(SessionStatus.REVOKED);
        assertThat(existing.getRevokedReason()).isEqualTo(SessionConstants.TOKEN_REUSE_DETECTED);
        assertThat(existing.getRevokedAt()).isNotNull();
        verify(deviceSessionRepository).saveAll(List.of(existing));
        verify(deviceSessionRepository).flush();
        verify(refreshTokenRepository).revokeAllActiveByUserId(
                eq(activeUser.getId()), any(Instant.class), eq(SessionConstants.TOKEN_REUSE_DETECTED));
    }

    @Test
    void refresh_withTokenOfReplacedSession_revokesOnlyThatTokenAndThrows401() {
        String rawOld = jwtTokenProvider.generateRawRefreshToken();
        String hashOld = jwtTokenProvider.hashRefreshToken(rawOld);
        DeviceSession replacedSession = activeSession(UUID.randomUUID(), "old-device");
        replacedSession.revoke(SessionStatus.REPLACED, SessionConstants.REPLACED_BY_NEW_DEVICE, Instant.now());

        RefreshToken stored = RefreshToken.builder()
                .id(UUID.randomUUID())
                .user(activeUser)
                .session(replacedSession)
                .tokenHash(hashOld)
                .expiresAt(Instant.now().plus(Duration.ofDays(3)))
                .build();

        when(refreshTokenRepository.findByTokenHashWithUserForUpdate(hashOld)).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> authService.refresh(new RefreshRequest(rawOld)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        assertThat(stored.isRevoked()).isTrue();
        assertThat(stored.getRevokedReason()).isEqualTo(SessionConstants.REPLACED_BY_NEW_DEVICE);
        verify(refreshTokenRepository).save(stored);
        verify(refreshTokenRepository, never()).revokeAllActiveByUserId(any(), any(), any());
    }

    @Test
    void login_onNewDevice_revokesPreviousSessionAndIssuesNewSession() {
        when(userRepository.findByPhoneNumberForUpdate("0912345678")).thenReturn(Optional.of(activeUser));
        DeviceSession oldSession = activeSession(UUID.randomUUID(), "old-device");
        when(deviceSessionRepository.findActiveByUserId(activeUser.getId(), SessionStatus.ACTIVE))
                .thenReturn(List.of(oldSession));
        stubNewSessionSave();

        AuthResponse resp = authService.login(
                new LoginRequest("0912345678", "OldPass@123"),
                new DeviceInfo("new-device", "iPhone 15", "IOS", "TestAgent/1.0", "10.0.0.1"));

        assertThat(oldSession.getStatus()).isEqualTo(SessionStatus.REPLACED);
        assertThat(oldSession.getRevokedReason()).isEqualTo(SessionConstants.REPLACED_BY_NEW_DEVICE);
        assertThat(oldSession.getRevokedAt()).isNotNull();
        assertThat(resp.sessionId()).isNotNull().isNotEqualTo(oldSession.getId());
        verify(deviceSessionRepository).saveAll(List.of(oldSession));
        verify(deviceSessionRepository).flush();
        verify(refreshTokenRepository).revokeAllActiveByUserId(
                eq(activeUser.getId()), any(Instant.class), eq(SessionConstants.REPLACED_BY_NEW_DEVICE));

        ArgumentCaptor<DeviceSession> sessionCaptor = ArgumentCaptor.forClass(DeviceSession.class);
        verify(deviceSessionRepository).save(sessionCaptor.capture());
        assertThat(sessionCaptor.getValue().getDeviceId()).isEqualTo("new-device");
        assertThat(sessionCaptor.getValue().getPlatform()).isEqualTo("IOS");
    }

    @Test
    void login_onSameDevice_logsOutOldSessionWithReloginReason() {
        when(userRepository.findByPhoneNumberForUpdate("0912345678")).thenReturn(Optional.of(activeUser));
        DeviceSession oldSession = activeSession(UUID.randomUUID(), "device-same");
        when(deviceSessionRepository.findActiveByUserId(activeUser.getId(), SessionStatus.ACTIVE))
                .thenReturn(List.of(oldSession));
        stubNewSessionSave();

        AuthResponse resp = authService.login(
                new LoginRequest("0912345678", "OldPass@123"),
                new DeviceInfo("device-same", "Same Phone", "ANDROID", null, null));

        assertThat(oldSession.getStatus()).isEqualTo(SessionStatus.LOGGED_OUT);
        assertThat(oldSession.getRevokedReason()).isEqualTo(SessionConstants.RELOGIN_SAME_DEVICE);
        assertThat(resp.sessionId()).isNotEqualTo(oldSession.getId());
        verify(refreshTokenRepository).revokeAllActiveByUserId(
                eq(activeUser.getId()), any(Instant.class), eq(SessionConstants.RELOGIN_SAME_DEVICE));
    }

    @Test
    void changePassword_clearsMustChangeFlagAndRevokesAllTokens() {
        when(userRepository.findById(activeUser.getId())).thenReturn(Optional.of(activeUser));
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(refreshTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        stubNewSessionSave();

        AuthResponse resp = authService.changePassword(
                activeUser.getId(), null,
                new ChangePasswordRequest("OldPass@123", "NewPass@456"),
                DeviceInfo.empty());

        assertThat(activeUser.isMustChangePassword()).isFalse();
        assertThat(resp.user().mustChangePassword()).isFalse();
        assertThat(resp.sessionId()).isNotNull();
        verify(refreshTokenRepository).revokeAllActiveByUserId(
                eq(activeUser.getId()), any(Instant.class), eq(SessionConstants.PASSWORD_CHANGED));
        verify(deviceSessionRepository).save(any(DeviceSession.class));
    }

    @Test
    void logout_logoutAll_revokesAllActiveSessionsAndTokensWithUserLogoutAllReason() {
        DeviceSession s1 = activeSession(UUID.randomUUID(), "device-1");
        DeviceSession s2 = activeSession(UUID.randomUUID(), "device-2");
        when(deviceSessionRepository.findActiveByUserId(activeUser.getId(), SessionStatus.ACTIVE))
                .thenReturn(List.of(s1, s2));

        authService.logout(activeUser.getId(), s1.getId(), new LogoutRequest(null, true));

        assertThat(s1.getStatus()).isEqualTo(SessionStatus.LOGGED_OUT);
        assertThat(s1.getRevokedReason()).isEqualTo(SessionConstants.USER_LOGOUT_ALL);
        assertThat(s1.getRevokedAt()).isNotNull();
        assertThat(s2.getStatus()).isEqualTo(SessionStatus.LOGGED_OUT);
        assertThat(s2.getRevokedReason()).isEqualTo(SessionConstants.USER_LOGOUT_ALL);
        assertThat(s2.getRevokedAt()).isNotNull();
        verify(deviceSessionRepository).saveAll(List.of(s1, s2));
        verify(deviceSessionRepository).flush();
        verify(refreshTokenRepository).revokeAllActiveByUserId(
                eq(activeUser.getId()), any(Instant.class), eq(SessionConstants.USER_LOGOUT_ALL));
    }

    @Test
    void logout_withoutRefreshToken_fallsBackToCurrentSession() {
        DeviceSession session = activeSession(UUID.randomUUID(), "device-1");
        when(deviceSessionRepository.findByIdAndUserId(session.getId(), activeUser.getId()))
                .thenReturn(Optional.of(session));

        authService.logout(activeUser.getId(), session.getId(), new LogoutRequest("  ", false));

        assertThat(session.getStatus()).isEqualTo(SessionStatus.LOGGED_OUT);
        assertThat(session.getRevokedReason()).isEqualTo(SessionConstants.USER_LOGOUT);
        assertThat(session.getRevokedAt()).isNotNull();
        verify(refreshTokenRepository, never()).findByTokenHashWithUser(any());
        verify(deviceSessionRepository).save(session);
        verify(refreshTokenRepository).revokeAllActiveBySessionId(
                eq(session.getId()), any(Instant.class), eq(SessionConstants.USER_LOGOUT));
    }

    @Test
    void logoutDevice_otherUsersSession_throws404AndKeepsActive() {
        UUID ownerId = UUID.randomUUID();
        UUID targetSessionId = UUID.randomUUID();
        when(deviceSessionRepository.findByIdAndUserId(targetSessionId, ownerId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.logoutDevice(ownerId, targetSessionId))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);

        verify(deviceSessionRepository, never()).save(any());
        verify(refreshTokenRepository, never()).revokeAllActiveBySessionId(any(), any(), any());
    }

    @Test
    void logoutDevice_ownSession_revokesSessionAndTokens() {
        DeviceSession session = activeSession(UUID.randomUUID(), "device-1");
        when(deviceSessionRepository.findByIdAndUserId(session.getId(), activeUser.getId()))
                .thenReturn(Optional.of(session));

        authService.logoutDevice(activeUser.getId(), session.getId());

        assertThat(session.getStatus()).isEqualTo(SessionStatus.LOGGED_OUT);
        assertThat(session.getRevokedReason()).isEqualTo(SessionConstants.USER_LOGOUT_DEVICE);
        assertThat(session.getRevokedAt()).isNotNull();
        verify(deviceSessionRepository).save(session);
        verify(refreshTokenRepository).revokeAllActiveBySessionId(
                eq(session.getId()), any(Instant.class), eq(SessionConstants.USER_LOGOUT_DEVICE));
    }

    @Test
    void validateSession_unknownSession_returnsNotFound() {
        UUID sessionId = UUID.randomUUID();
        when(deviceSessionRepository.findByIdWithUser(sessionId)).thenReturn(Optional.empty());

        SessionValidationResponse res = authService.validateSession(sessionId, activeUser.getId());

        assertThat(res.active()).isFalse();
        assertThat(res.status()).isNull();
        assertThat(res.reason()).isEqualTo("NOT_FOUND");
    }

    @Test
    void validateSession_wrongUser_returnsUserMismatch() {
        UUID sessionId = UUID.randomUUID();
        DeviceSession session = activeSession(sessionId, "device-1");
        when(deviceSessionRepository.findByIdWithUser(sessionId)).thenReturn(Optional.of(session));

        SessionValidationResponse res = authService.validateSession(sessionId, UUID.randomUUID());

        assertThat(res.active()).isFalse();
        assertThat(res.reason()).isEqualTo("USER_MISMATCH");
    }

    @Test
    void validateSession_replacedSession_returnsInactiveReplaced() {
        UUID sessionId = UUID.randomUUID();
        DeviceSession replaced = activeSession(sessionId, "old-device");
        replaced.revoke(SessionStatus.REPLACED, SessionConstants.REPLACED_BY_NEW_DEVICE, Instant.now());
        when(deviceSessionRepository.findByIdWithUser(sessionId)).thenReturn(Optional.of(replaced));

        SessionValidationResponse res = authService.validateSession(sessionId, activeUser.getId());

        assertThat(res.active()).isFalse();
        assertThat(res.status()).isEqualTo(SessionStatus.REPLACED);
        assertThat(res.reason()).isEqualTo(SessionConstants.REPLACED_BY_NEW_DEVICE);
    }

    @Test
    void validateSession_lockedUser_revokesSessionAndReturnsAdminLocked() {
        UUID sessionId = UUID.randomUUID();
        DeviceSession session = activeSession(sessionId, "device-1");
        activeUser.setActive(false);
        when(deviceSessionRepository.findByIdWithUser(sessionId)).thenReturn(Optional.of(session));

        SessionValidationResponse res = authService.validateSession(sessionId, activeUser.getId());

        assertThat(res.active()).isFalse();
        assertThat(res.status()).isEqualTo(SessionStatus.REVOKED);
        assertThat(res.reason()).isEqualTo(SessionConstants.ADMIN_LOCKED);
        assertThat(session.getStatus()).isEqualTo(SessionStatus.REVOKED);
        verify(deviceSessionRepository).save(session);
        verify(refreshTokenRepository).revokeAllActiveByUserId(
                eq(activeUser.getId()), any(Instant.class), eq(SessionConstants.ADMIN_LOCKED));
    }
}
