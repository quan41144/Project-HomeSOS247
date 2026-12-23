package com.homesos247.user.privacy;

import com.homesos247.user.config.GlobalExceptionHandler;
import com.homesos247.user.config.SecurityConfig;
import com.homesos247.user.privacy.controller.PrivacyController;
import com.homesos247.user.privacy.dto.PrivacyDtos.AnonymizeResultResponse;
import com.homesos247.user.privacy.service.PrivacyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig(classes = PrivacyControllerSecurityTest.TestWebConfig.class)
@TestPropertySource(properties = "app.security.internal-service-token=test-internal-token-2026")
class PrivacyControllerSecurityTest {

    @Configuration
    @EnableWebMvc
    @Import({SecurityConfig.class, PrivacyController.class, GlobalExceptionHandler.class})
    static class TestWebConfig {}

    @Autowired
    private WebApplicationContext wac;

    @MockitoBean
    private PrivacyService privacyService;

    private MockMvc mockMvc;
    private static final String INTERNAL_TOKEN = "test-internal-token-2026";
    private final UUID actorId = UUID.randomUUID();
    private final UUID targetUserId = UUID.randomUUID();

    @BeforeEach
    void setup() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(wac).apply(springSecurity()).build();
    }

    @Test
    void bypassWithoutInternalToken_returns403() throws Exception {
        mockMvc.perform(delete("/api/v1/privacy/me")
                        .header("X-User-Id", actorId.toString())
                        .header("X-User-Role", "CUSTOMER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Pass@123\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN_BYPASS"));
    }

    @Test
    void staffCallingDeleteMe_returns403() throws Exception {
        mockMvc.perform(delete("/api/v1/privacy/me")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", actorId.toString())
                        .header("X-User-Role", "STAFF")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Pass@123\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerCallingDeleteMe_returns200() throws Exception {
        when(privacyService.deleteMyCustomerAccount(eq(actorId), any()))
                .thenReturn(new AnonymizeResultResponse(actorId, 1, 2, 1, 0, Instant.now()));

        mockMvc.perform(delete("/api/v1/privacy/me")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", actorId.toString())
                        .header("X-User-Role", "CUSTOMER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"currentPassword\":\"Pass@123\",\"reason\":\"Không sử dụng nữa\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.deletedAddresses").value(1));
    }

    @Test
    void customerCallingAdminAnonymize_returns403() throws Exception {
        mockMvc.perform(post("/api/v1/privacy/admin/users/{id}/anonymize", targetUserId)
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", actorId.toString())
                        .header("X-User-Role", "CUSTOMER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Yêu cầu xóa\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCallingAnonymize_returns200() throws Exception {
        when(privacyService.anonymizeUserByAdmin(eq(actorId), eq(targetUserId), any()))
                .thenReturn(new AnonymizeResultResponse(targetUserId, 2, 1, 0, 3, Instant.now()));

        mockMvc.perform(post("/api/v1/privacy/admin/users/{id}/anonymize", targetUserId)
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", actorId.toString())
                        .header("X-User-Role", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Kỹ thuật viên nghỉ việc\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.cancelledFutureShifts").value(3));
    }

    @Test
    void adminCallingAnonymize_blankReason_returns400() throws Exception {
        mockMvc.perform(post("/api/v1/privacy/admin/users/{id}/anonymize", targetUserId)
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", actorId.toString())
                        .header("X-User-Role", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorCode").value("VALIDATION_ERROR"));
    }
}
