package com.homesos247.user.auth.dto;

import com.homesos247.common.enums.Role;
import jakarta.validation.constraints.*;

import java.util.UUID;

public final class AuthDtos {
    private AuthDtos() {}

    public record RegisterRequest(
            @NotBlank @Pattern(regexp = "^0\\d{9}$", message = "Số điện thoại phải gồm 10 chữ số bắt đầu bằng 0")
            String phoneNumber,
            @Email String email,
            @NotBlank @Size(min = 8, max = 72) String password,
            @NotBlank @Size(min = 2, max = 150) String fullName
    ) {}

    public record LoginRequest(
            @NotBlank String phoneNumber,
            @NotBlank String password
    ) {}

    public record RefreshRequest(@NotBlank String refreshToken) {}

    public record LogoutRequest(@NotBlank String refreshToken, boolean logoutAll) {}

    public record ChangePasswordRequest(
            @NotBlank String currentPassword,
            @NotBlank @Size(min = 8, max = 72) String newPassword
    ) {}

    public record UserSummary(
            UUID id,
            String phoneNumber,
            String email,
            String fullName,
            Role role,
            boolean mustChangePassword
    ) {}

    public record AuthResponse(
            String accessToken,
            long expiresInSeconds,
            String refreshToken,
            UserSummary user
    ) {}
}
