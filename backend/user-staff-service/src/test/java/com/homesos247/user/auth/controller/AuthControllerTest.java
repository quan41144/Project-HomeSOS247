package com.homesos247.user.auth.controller;

import com.homesos247.common.enums.Role;
import com.homesos247.common.security.InternalTokenAuthFilter;
import com.homesos247.user.auth.dto.AuthDtos.AuthResponse;
import com.homesos247.user.auth.dto.AuthDtos.DeviceInfo;
import com.homesos247.user.auth.dto.AuthDtos.UserSummary;
import com.homesos247.user.auth.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    private static final String INTERNAL_TOKEN = "test-internal-token";

    @Mock
    private AuthService authService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new AuthController(authService))
                .addFilters(new InternalTokenAuthFilter(INTERNAL_TOKEN))
                .build();
    }

    @Test
    void loginWithoutInternalTokenReturns403ForbiddenBypass() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"0900000000\",\"password\":\"AdminInit@2026!\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN_BYPASS"));
    }

    @Test
    void loginWithInternalTokenReturnsAuthResponse() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        when(authService.login(any(), any())).thenReturn(new AuthResponse(
                "jwt-access-token",
                900L,
                "raw-refresh-token",
                sessionId,
                new UserSummary(userId, "0900000000", "admin@homesos247.local",
                        "System Administrator", Role.ADMIN, true, true)
        ));

        mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-Device-Id", "device-abc-123")
                        .header("X-Device-Name", "Chrome Windows")
                        .header("X-Device-Platform", "WEB_ADMIN")
                        .header("User-Agent", "TestBrowser/1.0")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"0900000000\",\"password\":\"AdminInit@2026!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").value("jwt-access-token"))
                .andExpect(jsonPath("$.data.sessionId").value(sessionId.toString()))
                .andExpect(jsonPath("$.data.user.mustChangePassword").value(true));

        ArgumentCaptor<DeviceInfo> deviceCaptor = ArgumentCaptor.forClass(DeviceInfo.class);
        verify(authService).login(any(), deviceCaptor.capture());
        DeviceInfo captured = deviceCaptor.getValue();
        assertEquals("device-abc-123", captured.deviceId());
        assertEquals("Chrome Windows", captured.deviceName());
        assertEquals("WEB_ADMIN", captured.platform());
        assertEquals("TestBrowser/1.0", captured.userAgent());
        assertNotNull(captured.ipAddress());
    }

    @Test
    void registerRejectsInvalidPhoneFormat() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"12345\",\"email\":\"user@example.com\",\"password\":\"Password@123\",\"fullName\":\"Test\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void registerReturnsPendingEmailVerification() throws Exception {
        when(authService.register(any())).thenReturn(
                new com.homesos247.user.auth.dto.AuthDtos.RegisterResponse("user@example.com", true));

        mockMvc.perform(post("/api/v1/auth/register")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"0912345678\",\"email\":\"user@example.com\",\"password\":\"Password@123\",\"fullName\":\"Test User\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.email").value("user@example.com"))
                .andExpect(jsonPath("$.data.requiresEmailVerification").value(true));
    }

    @Test
    void verifyEmailRejectsInvalidCodeFormat() throws Exception {
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@example.com\",\"code\":\"abc\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void verifyEmailWithInternalTokenDelegatesToService() throws Exception {
        mockMvc.perform(post("/api/v1/auth/verify-email")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"user@example.com\",\"code\":\"123456\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        verify(authService).verifyEmail(any());
    }
}
