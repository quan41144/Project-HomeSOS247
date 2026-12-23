package com.homesos247.user.staff;

import com.homesos247.user.config.GlobalExceptionHandler;
import com.homesos247.user.config.SecurityConfig;
import com.homesos247.user.staff.controller.AdminStaffController;
import com.homesos247.user.staff.dto.StaffDtos.RevealCccdResponse;
import com.homesos247.user.staff.entity.CccdPhotoSide;
import com.homesos247.user.staff.service.StaffService;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig(classes = AdminStaffCccdSecurityTest.TestWebConfig.class)
@TestPropertySource(properties = "app.security.internal-service-token=test-internal-token-2026")
class AdminStaffCccdSecurityTest {

    @Configuration
    @EnableWebMvc
    @Import({SecurityConfig.class, AdminStaffController.class, GlobalExceptionHandler.class})
    static class TestWebConfig {}

    @Autowired
    private WebApplicationContext wac;

    @MockitoBean
    private StaffService staffService;

    private MockMvc mockMvc;
    private static final String INTERNAL_TOKEN = "test-internal-token-2026";
    private final UUID staffId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();

    @BeforeEach
    void setup() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(wac).apply(springSecurity()).build();
    }

    @Test
    void bypassWithoutInternalToken_returns403() throws Exception {
        mockMvc.perform(post("/api/v1/admin/staff/{id}/cccd/reveal", staffId)
                        .header("X-User-Id", actorId.toString())
                        .header("X-User-Role", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Kiểm tra hồ sơ\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN_BYPASS"));
    }

    @Test
    void customerCallingRevealCccd_returns403() throws Exception {
        mockMvc.perform(post("/api/v1/admin/staff/{id}/cccd/reveal", staffId)
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", actorId.toString())
                        .header("X-User-Role", "CUSTOMER")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Xem thử\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void staffCallingViewTempCccdPhoto_returns403() throws Exception {
        mockMvc.perform(get("/api/v1/admin/staff/{id}/cccd/photos/{side}", staffId, CccdPhotoSide.FRONT)
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", actorId.toString())
                        .header("X-User-Role", "STAFF"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCallingRevealCccd_returns200() throws Exception {
        when(staffService.revealCccd(eq(actorId), eq(staffId), any()))
                .thenReturn(new RevealCccdResponse(staffId, "STF-001", "001206012345", Instant.now()));

        mockMvc.perform(post("/api/v1/admin/staff/{id}/cccd/reveal", staffId)
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", actorId.toString())
                        .header("X-User-Role", "ADMIN")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Đối chiếu hồ sơ tuyển dụng\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.cccdNumber").value("001206012345"));
    }
}
