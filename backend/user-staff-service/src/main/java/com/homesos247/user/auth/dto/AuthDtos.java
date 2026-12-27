package com.homesos247.user.auth.dto;

import com.homesos247.common.enums.Role;
import com.homesos247.user.auth.entity.SessionStatus;
import jakarta.validation.constraints.*;

import java.time.Instant;
import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() {}

    public record DeviceInfo(
            String deviceId,
            String deviceName,
            String platform,
            String userAgent,
            String ipAddress
    ) {
        public static DeviceInfo empty() {
            return new DeviceInfo(null, null, null, null, null);
        }
    }

    public record RegisterRequest(
            @NotBlank @Pattern(regexp = "^0\\d{9}$", message = "Số điện thoại phải gồm 10 chữ số bắt đầu bằng 0")
            String phoneNumber,
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(min = 2, max = 150) String fullName
    ) {
        @Override
        public String toString() {
            return "RegisterRequest[phoneNumber=" + phoneNumber + ", email=" + email
                    + ", password=***, fullName=" + fullName + "]";
        }
    }

    public record RegisterResponse(
            String email,
            boolean requiresEmailVerification
    ) {}

    public record VerifyEmailRequest(
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank @Pattern(regexp = "^\\d{6}$", message = "Mã xác minh phải gồm đúng 6 chữ số")
            String code
    ) {
        @Override
        public String toString() {
            return "VerifyEmailRequest[email=" + email + ", code=***]";
        }
    }

    public record ResendVerificationRequest(
            @NotBlank @Email @Size(max = 255) String email
    ) {}

    public record LoginRequest(
            @NotBlank String phoneNumber,
            @NotBlank String password
    ) {
        @Override
        public String toString() {
            return "LoginRequest[phoneNumber=" + phoneNumber + ", password=***]";
        }
    }

    public record RefreshRequest(@NotBlank String refreshToken) {
        @Override
        public String toString() {
            return "RefreshRequest[refreshToken=***]";
        }
    }

    public record LogoutRequest(@NotBlank String refreshToken, boolean logoutAll) {
        @Override
        public String toString() {
            return "LogoutRequest[refreshToken=***, logoutAll=" + logoutAll + "]";
        }
    }

    public record ChangePasswordRequest(
            @NotBlank String currentPassword,
            @NotBlank @Size(min = 8, max = 72) String newPassword
    ) {
        @Override
        public String toString() {
            return "ChangePasswordRequest[currentPassword=***, newPassword=***]";
        }
    }

    public record UserSummary(
            UUID id,
            String phoneNumber,
            String email,
            String fullName,
            Role role,
            boolean mustChangePassword,
            boolean emailVerified
    ) {}

    public record AuthResponse(
            String accessToken,
            long expiresInSeconds,
            String refreshToken,
            UUID sessionId,
            UserSummary user
    ) {
        /** Không bao giờ in token thật nếu DTO bị log ngoài ý muốn/exception message. */
        @Override
        public String toString() {
            return "AuthResponse[accessToken=***, expiresInSeconds=" + expiresInSeconds
                    + ", refreshToken=***, sessionId=***, user=" + user + "]";
        }
    }

    public record DeviceSessionResponse(
            UUID sessionId,
            String deviceId,
            String deviceName,
            String platform,
            String userAgent,
            String ipAddress,
            boolean active,
            boolean current,
            String status,
            String revokedReason,
            Instant createdAt,
            Instant lastActiveAt,
            Instant revokedAt
    ) {}

    public record SessionValidationResponse(
            UUID sessionId,
            UUID userId,
            boolean active,
            SessionStatus status,
            String reason
    ) {}
}
