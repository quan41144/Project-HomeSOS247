package com.homesos247.user.auth.controller;

import com.homesos247.common.enums.Role;
import com.homesos247.common.security.InternalTokenAuthFilter;
import com.homesos247.user.auth.dto.AuthDtos.AuthResponse;
import com.homesos247.user.auth.dto.AuthDtos.UserSummary;
import com.homesos247.user.auth.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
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
        when(authService.login(any())).thenReturn(new AuthResponse(
                "jwt-access-token",
                900L,
                "raw-refresh-token",
                new UserSummary(userId, "0900000000", "admin@homesos247.local",
                        "System Administrator", Role.ADMIN, true)
        ));

        mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"0900000000\",\"password\":\"AdminInit@2026!\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").value("jwt-access-token"))
                .andExpect(jsonPath("$.data.user.mustChangePassword").value(true));
    }

    @Test
    void registerRejectsInvalidPhoneFormat() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"12345\",\"password\":\"Password@123\",\"fullName\":\"Test\"}"))
                .andExpect(status().isBadRequest());
    }
}
