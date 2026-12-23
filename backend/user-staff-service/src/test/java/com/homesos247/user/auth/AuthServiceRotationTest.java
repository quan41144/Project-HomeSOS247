package com.homesos247.user.auth;

import com.homesos247.common.enums.Role;
import com.homesos247.user.auth.dto.AuthDtos.*;
import com.homesos247.user.auth.entity.RefreshToken;
import com.homesos247.user.auth.entity.User;
import com.homesos247.user.auth.repository.RefreshTokenRepository;
import com.homesos247.user.auth.repository.UserRepository;
import com.homesos247.user.auth.security.JwtTokenProvider;
import com.homesos247.user.auth.service.AuthService;
import com.homesos247.user.auth.service.impl.AuthServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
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

    private JwtTokenProvider jwtTokenProvider;
    private AuthService authService;
    private User activeUser;

    @BeforeEach
    void setup() {
        jwtTokenProvider = new JwtTokenProvider(
                "unit_test_jwt_secret_key_must_be_at_least_32_bytes_long",
                Duration.ofMinutes(15),
                Duration.ofDays(7)
        );
        authService = new AuthServiceImpl(
                userRepository, refreshTokenRepository, new BCryptPasswordEncoder(4), jwtTokenProvider);

        activeUser = User.builder()
                .id(UUID.randomUUID())
                .phoneNumber("0912345678")
                .fullName("Nguyễn Văn A")
                .passwordHash(new BCryptPasswordEncoder(4).encode("OldPass@123"))
                .role(Role.CUSTOMER)
                .active(true)
                .mustChangePassword(true)
                .build();
    }

    @Test
    void refresh_rotatesTokenAndRevokesOldToken() {
        String rawOld = jwtTokenProvider.generateRawRefreshToken();
        String hashOld = jwtTokenProvider.hashRefreshToken(rawOld);

        RefreshToken stored = RefreshToken.builder()
                .id(UUID.randomUUID())
                .user(activeUser)
                .tokenHash(hashOld)
                .expiresAt(Instant.now().plus(Duration.ofDays(3)))
                .build();

        when(refreshTokenRepository.findByTokenHashWithUser(hashOld)).thenReturn(Optional.of(stored));
        when(refreshTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AuthResponse resp = authService.refresh(new RefreshRequest(rawOld));

        assertThat(stored.isRevoked()).isTrue();
        assertThat(resp.refreshToken()).isNotBlank().isNotEqualTo(rawOld);
        assertThat(resp.accessToken()).isNotBlank();
        verify(refreshTokenRepository, times(2)).save(any(RefreshToken.class));
    }

    @Test
    void refresh_reusingRevokedToken_revokesAllUserSessionsAndThrows401() {
        String rawReused = jwtTokenProvider.generateRawRefreshToken();
        String hashReused = jwtTokenProvider.hashRefreshToken(rawReused);

        RefreshToken alreadyRevoked = RefreshToken.builder()
                .id(UUID.randomUUID())
                .user(activeUser)
                .tokenHash(hashReused)
                .expiresAt(Instant.now().plus(Duration.ofDays(3)))
                .revokedAt(Instant.now().minusSeconds(60))
                .build();

        when(refreshTokenRepository.findByTokenHashWithUser(hashReused))
                .thenReturn(Optional.of(alreadyRevoked));

        assertThatThrownBy(() -> authService.refresh(new RefreshRequest(rawReused)))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

        verify(refreshTokenRepository).revokeAllActiveByUserId(eq(activeUser.getId()), any(Instant.class));
    }

    @Test
    void changePassword_clearsMustChangeFlagAndRevokesAllTokens() {
        when(userRepository.findById(activeUser.getId())).thenReturn(Optional.of(activeUser));
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(refreshTokenRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AuthResponse resp = authService.changePassword(
                activeUser.getId(), new ChangePasswordRequest("OldPass@123", "NewPass@456"));

        assertThat(activeUser.isMustChangePassword()).isFalse();
        assertThat(resp.user().mustChangePassword()).isFalse();
        verify(refreshTokenRepository).revokeAllActiveByUserId(eq(activeUser.getId()), any(Instant.class));
    }
}
