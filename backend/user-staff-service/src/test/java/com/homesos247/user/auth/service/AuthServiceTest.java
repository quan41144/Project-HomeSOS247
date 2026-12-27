package com.homesos247.user.auth.service;

import com.homesos247.common.enums.Role;
import com.homesos247.user.auth.SessionConstants;
import com.homesos247.user.auth.dto.AuthDtos.*;
import com.homesos247.user.auth.entity.DeviceSession;
import com.homesos247.user.auth.entity.RefreshToken;
import com.homesos247.user.auth.entity.User;
import com.homesos247.user.auth.security.JwtTokenProvider;
import com.homesos247.user.auth.service.impl.AuthServiceImpl;
import com.homesos247.user.auth.repository.DeviceSessionRepository;
import com.homesos247.user.auth.repository.RefreshTokenRepository;
import com.homesos247.user.auth.repository.UserRepository;
import com.homesos247.user.auth.service.EmailVerificationService;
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
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private DeviceSessionRepository deviceSessionRepository;

    @Mock
    private EmailVerificationService emailVerificationService;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private JwtTokenProvider jwtTokenProvider;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        jwtTokenProvider = new JwtTokenProvider(
                "homesos247_test_jwt_secret_key_at_least_32_bytes_long",
                Duration.ofMinutes(15),
                Duration.ofDays(7)
        );
        authService = new AuthServiceImpl(
                userRepository, refreshTokenRepository, deviceSessionRepository,
                passwordEncoder, jwtTokenProvider, emailVerificationService);
    }

    private void stubDeviceSessionSave() {
        when(deviceSessionRepository.save(any(DeviceSession.class))).thenAnswer(inv -> {
            DeviceSession s = inv.getArgument(0);
            if (s.getId() == null) {
                s.setId(UUID.randomUUID());
            }
            return s;
        });
    }

    @Test
    void registerCreatesUnverifiedCustomerIssuesEmailCodeAndDoesNotOpenSession() {
        when(userRepository.existsByPhoneNumber("0912345678")).thenReturn(false);
        when(userRepository.existsByEmail("user@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(UUID.randomUUID());
            return u;
        });

        RegisterResponse res = authService.register(new RegisterRequest(
                "0912345678", "USER@example.com", "Password@123", "Nguyen Van A"));

        assertEquals("user@example.com", res.email());
        assertTrue(res.requiresEmailVerification());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        User saved = userCaptor.getValue();
        assertFalse(saved.isEmailVerified());
        assertEquals(Role.CUSTOMER, saved.getRole());
        assertTrue(passwordEncoder.matches("Password@123", saved.getPasswordHash()));
        verify(emailVerificationService).issueVerificationCode(saved, "user@example.com");
        verifyNoInteractions(deviceSessionRepository, refreshTokenRepository);
        assertNotNull(jwtTokenProvider);
    }

    @Test
    void registerRejectsDuplicatePhone() {
        when(userRepository.existsByPhoneNumber("0912345678")).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> authService.register(new RegisterRequest(
                        "0912345678", "user@example.com", "Password@123", "Nguyen Van A")));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verifyNoInteractions(emailVerificationService);
    }

    @Test
    void loginBlocksUnverifiedCustomerUntilEmailVerified() {
        User unverified = User.builder()
                .id(UUID.randomUUID())
                .phoneNumber("0912345678")
                .email("user@example.com")
                .passwordHash(passwordEncoder.encode("Password@123"))
                .fullName("Nguyen Van A")
                .role(Role.CUSTOMER)
                .active(true)
                .emailVerified(false)
                .build();
        when(userRepository.findByPhoneNumberForUpdate("0912345678")).thenReturn(Optional.of(unverified));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> authService.login(new LoginRequest("0912345678", "Password@123"), DeviceInfo.empty()));
        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        assertTrue(ex.getReason() != null && ex.getReason().contains("xác minh email"));

        unverified.setEmailVerified(true);
        stubDeviceSessionSave();
        AuthResponse res = authService.login(
                new LoginRequest("0912345678", "Password@123"), DeviceInfo.empty());
        assertNotNull(res.accessToken());
        assertTrue(res.user().emailVerified());
    }

    @Test
    void verifyEmailAndResendDelegateToEmailVerificationService() {
        authService.verifyEmail(new VerifyEmailRequest("user@example.com", "123456"));
        authService.resendVerification(new ResendVerificationRequest("user@example.com"));

        verify(emailVerificationService).verifyEmail("user@example.com", "123456");
        verify(emailVerificationService).resendVerificationCode("user@example.com");
    }

    @Test
    void loginRejectsLockedUserAndWrongPassword() {
        User locked = User.builder()
                .id(UUID.randomUUID())
                .phoneNumber("0912345678")
                .passwordHash(passwordEncoder.encode("Password@123"))
                .role(Role.STAFF)
                .active(false)
                .build();
        when(userRepository.findByPhoneNumberForUpdate("0912345678")).thenReturn(Optional.of(locked));

        ResponseStatusException lockedEx = assertThrows(ResponseStatusException.class,
                () -> authService.login(new LoginRequest("0912345678", "Password@123"), DeviceInfo.empty()));
        assertEquals(HttpStatus.FORBIDDEN, lockedEx.getStatusCode());

        // Sai mật khẩu trên tài khoản khóa vẫn trả 401 để tránh lộ trạng thái khóa qua lỗi xác thực
        ResponseStatusException lockedWrongPwEx = assertThrows(ResponseStatusException.class,
                () -> authService.login(new LoginRequest("0912345678", "WrongPassword"), DeviceInfo.empty()));
        assertEquals(HttpStatus.UNAUTHORIZED, lockedWrongPwEx.getStatusCode());

        locked.setActive(true);
        ResponseStatusException badPwEx = assertThrows(ResponseStatusException.class,
                () -> authService.login(new LoginRequest("0912345678", "WrongPassword"), DeviceInfo.empty()));
        assertEquals(HttpStatus.UNAUTHORIZED, badPwEx.getStatusCode());
    }

    @Test
    void refreshRotatesTokenAndRevokesAllOnReuse() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .phoneNumber("0900000000")
                .passwordHash(passwordEncoder.encode("AdminInit@2026!"))
                .fullName("System Administrator")
                .role(Role.ADMIN)
                .active(true)
                .mustChangePassword(true)
                .build();

        String rawToken = "sample-refresh-token";
        String hash = jwtTokenProvider.hashRefreshToken(rawToken);
        RefreshToken activeToken = RefreshToken.builder()
                .id(UUID.randomUUID())
                .user(user)
                .tokenHash(hash)
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        when(refreshTokenRepository.findByTokenHashWithUserForUpdate(hash)).thenReturn(Optional.of(activeToken));
        stubDeviceSessionSave();

        AuthResponse rotated = authService.refresh(new RefreshRequest(rawToken));
        assertNotNull(activeToken.getRevokedAt());
        assertNotEquals(rawToken, rotated.refreshToken());

        // Reusing the now-revoked token must revoke all active tokens for that user
        ResponseStatusException reuseEx = assertThrows(ResponseStatusException.class,
                () -> authService.refresh(new RefreshRequest(rawToken)));
        assertEquals(HttpStatus.UNAUTHORIZED, reuseEx.getStatusCode());
        verify(refreshTokenRepository).revokeAllActiveByUserId(
                eq(user.getId()), any(Instant.class), eq(SessionConstants.TOKEN_REUSE_DETECTED));
    }

    @Test
    void changePasswordClearsMustChangeFlagAndRevokesOldTokens() {
        UUID userId = UUID.randomUUID();
        User admin = User.builder()
                .id(userId)
                .phoneNumber("0900000000")
                .passwordHash(passwordEncoder.encode("AdminInit@2026!"))
                .fullName("System Administrator")
                .role(Role.ADMIN)
                .active(true)
                .mustChangePassword(true)
                .build();
        when(userRepository.findById(userId)).thenReturn(Optional.of(admin));
        stubDeviceSessionSave();

        AuthResponse res = authService.changePassword(
                userId, null, new ChangePasswordRequest("AdminInit@2026!", "NewStrongPass@2026!"), DeviceInfo.empty());

        assertFalse(admin.isMustChangePassword());
        assertFalse(res.user().mustChangePassword());
        assertTrue(passwordEncoder.matches("NewStrongPass@2026!", admin.getPasswordHash()));
        verify(refreshTokenRepository).revokeAllActiveByUserId(
                eq(userId), any(Instant.class), eq(SessionConstants.PASSWORD_CHANGED));
        verify(refreshTokenRepository).save(any(RefreshToken.class));
    }
}
