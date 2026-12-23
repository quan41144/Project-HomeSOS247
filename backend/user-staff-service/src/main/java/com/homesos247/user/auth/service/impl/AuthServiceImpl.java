package com.homesos247.user.auth.service.impl;

import com.homesos247.common.enums.Role;
import com.homesos247.user.auth.dto.AuthDtos.*;
import com.homesos247.user.auth.entity.RefreshToken;
import com.homesos247.user.auth.entity.User;
import com.homesos247.user.auth.repository.RefreshTokenRepository;
import com.homesos247.user.auth.repository.UserRepository;
import com.homesos247.user.auth.security.JwtTokenProvider;
import com.homesos247.user.auth.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest req) {
        String phone = req.phoneNumber().trim();
        String email = (req.email() == null || req.email().isBlank())
                ? null : req.email().trim().toLowerCase();

        if (userRepository.existsByPhoneNumber(phone)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Số điện thoại đã được đăng ký");
        }
        if (email != null && userRepository.existsByEmail(email)) {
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
                .build();

        userRepository.save(user);
        return issueTokenPair(user);
    }

    @Override
    @Transactional
    public AuthResponse login(LoginRequest req) {
        User user = userRepository.findByPhoneNumber(req.phoneNumber().trim())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Sai số điện thoại hoặc mật khẩu"));

        if (!user.isActive()) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản đã bị khóa");
        }
        if (!passwordEncoder.matches(req.password(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sai số điện thoại hoặc mật khẩu");
        }
        return issueTokenPair(user);
    }

    @Override
    @Transactional(noRollbackFor = ResponseStatusException.class)
    public AuthResponse refresh(RefreshRequest req) {
        Instant now = Instant.now();
        String hash = jwtTokenProvider.hashRefreshToken(req.refreshToken());

        RefreshToken stored = refreshTokenRepository.findByTokenHashWithUser(hash)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Refresh token không hợp lệ"));

        if (stored.isRevoked()) {
            refreshTokenRepository.revokeAllActiveByUserId(stored.getUser().getId(), now);
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Phiên bị thu hồi do phát hiện dùng lại refresh token cũ");
        }
        if (stored.isExpired(now) || !stored.getUser().isActive()) {
            stored.setRevokedAt(now);
            refreshTokenRepository.save(stored);
            throw new ResponseStatusException(
                    HttpStatus.UNAUTHORIZED, "Refresh token hết hạn hoặc tài khoản bị khóa");
        }

        stored.setRevokedAt(now);
        refreshTokenRepository.save(stored);
        return issueTokenPair(stored.getUser());
    }

    @Override
    @Transactional
    public void logout(UUID currentUserId, LogoutRequest req) {
        Instant now = Instant.now();
        if (req.logoutAll()) {
            refreshTokenRepository.revokeAllActiveByUserId(currentUserId, now);
            return;
        }
        String hash = jwtTokenProvider.hashRefreshToken(req.refreshToken());
        refreshTokenRepository.findByTokenHashWithUser(hash).ifPresent(rt -> {
            if (rt.getUser().getId().equals(currentUserId) && !rt.isRevoked()) {
                rt.setRevokedAt(now);
                refreshTokenRepository.save(rt);
            }
        });
    }

    @Override
    @Transactional
    public AuthResponse changePassword(UUID currentUserId, ChangePasswordRequest req) {
        User user = userRepository.findById(currentUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Không tìm thấy người dùng"));

        if (!passwordEncoder.matches(req.currentPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu hiện tại không đúng");
        }
        if (passwordEncoder.matches(req.newPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu mới phải khác mật khẩu hiện tại");
        }

        user.setPasswordHash(passwordEncoder.encode(req.newPassword()));
        user.setMustChangePassword(false);
        userRepository.save(user);

        refreshTokenRepository.revokeAllActiveByUserId(user.getId(), Instant.now());
        return issueTokenPair(user);
    }

    @Override
    @Transactional(readOnly = true)
    public UserSummary getMe(UUID currentUserId) {
        User user = userRepository.findById(currentUserId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Không tìm thấy người dùng"));
        return toSummary(user);
    }

    private AuthResponse issueTokenPair(User user) {
        Instant now = Instant.now();
        String accessToken = jwtTokenProvider.generateAccessToken(user);
        String rawRefreshToken = jwtTokenProvider.generateRawRefreshToken();

        refreshTokenRepository.save(RefreshToken.builder()
                .user(user)
                .tokenHash(jwtTokenProvider.hashRefreshToken(rawRefreshToken))
                .expiresAt(jwtTokenProvider.computeRefreshExpiry(now))
                .build());

        return new AuthResponse(
                accessToken,
                jwtTokenProvider.accessTokenExpiresInSeconds(),
                rawRefreshToken,
                toSummary(user)
        );
    }

    private UserSummary toSummary(User user) {
        return new UserSummary(
                user.getId(),
                user.getPhoneNumber(),
                user.getEmail(),
                user.getFullName(),
                user.getRole(),
                user.isMustChangePassword()
        );
    }
}
