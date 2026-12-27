package com.homesos247.user.auth.dto;

import com.homesos247.common.enums.Role;
import com.homesos247.user.auth.dto.AuthDtos.*;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthDtoRedactionTest {

    @Test
    void authResponseToStringNeverLeaksTokens() {
        AuthResponse response = new AuthResponse(
                "eyJhbGciOiJIUzI1NiJ9.secret-access-token",
                900L,
                "secret-refresh-token-value",
                UUID.randomUUID(),
                new UserSummary(UUID.randomUUID(), "0900000000", null,
                        "System Administrator", Role.ADMIN, true, true)
        );

        String rendered = response.toString();
        assertFalse(rendered.contains("secret-access-token"));
        assertFalse(rendered.contains("secret-refresh-token-value"));
        assertTrue(rendered.contains("accessToken=***"));
        assertTrue(rendered.contains("refreshToken=***"));
    }

    @Test
    void authRequestToStringNeverLeaksPasswordOrRefreshToken() {
        assertFalse(new RegisterRequest("0912345678", null, "P@ssw0rd!Secret", "Nguyen Van A")
                .toString().contains("P@ssw0rd!Secret"));
        assertFalse(new LoginRequest("0912345678", "P@ssw0rd!Secret")
                .toString().contains("P@ssw0rd!Secret"));
        assertFalse(new RefreshRequest("raw-refresh-token-secret")
                .toString().contains("raw-refresh-token-secret"));
        assertFalse(new LogoutRequest("raw-refresh-token-secret", false)
                .toString().contains("raw-refresh-token-secret"));
        assertFalse(new ChangePasswordRequest("OldSecret!1", "NewSecret!2")
                .toString().contains("OldSecret!1"));
        assertFalse(new ChangePasswordRequest("OldSecret!1", "NewSecret!2")
                .toString().contains("NewSecret!2"));
        assertFalse(new VerifyEmailRequest("user@example.com", "654321")
                .toString().contains("654321"));
    }
}
