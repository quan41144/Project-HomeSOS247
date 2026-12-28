package com.homesos247.user.auth.controller;

import com.homesos247.user.auth.dto.AuthDtos.LogoutRequest;
import com.homesos247.user.auth.service.AuthService;
import com.homesos247.user.config.GlobalExceptionHandler;
import com.homesos247.user.config.SecurityConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig(classes = AuthLogoutControllerTest.TestWebConfig.class)
@TestPropertySource(properties = "app.security.internal-service-token=test-internal-token-2026")
class AuthLogoutControllerTest {

    @Configuration
    @EnableWebMvc
    @Import({SecurityConfig.class, AuthController.class, GlobalExceptionHandler.class})
    static class TestWebConfig {}

    @Autowired
    private WebApplicationContext wac;

    @MockitoBean
    private AuthService authService;

    private MockMvc mockMvc;
    private static final String INTERNAL_TOKEN = "test-internal-token-2026";
    private final UUID userId = UUID.randomUUID();
    private final UUID sessionId = UUID.randomUUID();

    @BeforeEach
    void setup() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(wac).apply(springSecurity()).build();
    }

    @Test
    void logoutAllWithoutRefreshToken_returns200AndDelegatesToService() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", userId.toString())
                        .header("X-User-Role", "STAFF")
                        .header("X-Session-Id", sessionId.toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"logoutAll\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        ArgumentCaptor<LogoutRequest> captor = ArgumentCaptor.forClass(LogoutRequest.class);
        verify(authService).logout(eq(userId), eq(sessionId), captor.capture());
        assertTrue(captor.getValue().logoutAll());
        assertEquals(null, captor.getValue().refreshToken());
    }

    @Test
    void logoutWithBlankRefreshToken_returns200InsteadOfValidationError() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", userId.toString())
                        .header("X-User-Role", "CUSTOMER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"\",\"logoutAll\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        ArgumentCaptor<LogoutRequest> captor = ArgumentCaptor.forClass(LogoutRequest.class);
        verify(authService).logout(eq(userId), isNull(), captor.capture());
        assertFalse(captor.getValue().logoutAll());
        assertEquals("", captor.getValue().refreshToken());
    }

    @Test
    void logoutWithoutInternalToken_returns403ForbiddenBypass() throws Exception {
        mockMvc.perform(post("/api/v1/auth/logout")
                        .header("X-User-Id", userId.toString())
                        .header("X-User-Role", "STAFF")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"logoutAll\":true}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN_BYPASS"));
    }
}
