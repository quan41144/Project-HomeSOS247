package com.homesos247.user.config;

import com.homesos247.common.security.InternalTokenAuthFilter;
import com.homesos247.user.auth.controller.AuthController;
import com.homesos247.user.auth.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.server.ResponseStatusException;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class GlobalExceptionHandlerTest {

    private static final String INTERNAL_TOKEN = "test-internal-token";

    @Mock
    private AuthService authService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new AuthController(authService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(new InternalTokenAuthFilter(INTERNAL_TOKEN))
                .build();
    }

    @Test
    void responseStatusExceptionFormatsAsApiResponse() throws Exception {
        when(authService.login(any(), any())).thenThrow(
                new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sai số điện thoại hoặc mật khẩu"));

        mockMvc.perform(post("/api/v1/auth/login")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"0900000000\",\"password\":\"WrongPass\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Sai số điện thoại hoặc mật khẩu"));
    }

    @Test
    void dataIntegrityViolationFormatsAsConflictApiResponse() throws Exception {
        when(authService.register(any())).thenThrow(new DataIntegrityViolationException("duplicate"));

        mockMvc.perform(post("/api/v1/auth/register")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"phoneNumber\":\"0912345678\",\"email\":\"user@example.com\",\"password\":\"Password@123\",\"fullName\":\"Test User\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorCode").value("DATA_CONFLICT"));
    }
}
