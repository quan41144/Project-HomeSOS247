package com.homesos247.commerce;

import com.homesos247.common.security.InternalTokenAuthFilter;
import com.homesos247.common.web.GlobalExceptionHandler;
import com.homesos247.commerce.web.CatalogController;
import com.homesos247.commerce.web.InternalCatalogController;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CatalogControllerTest {

    private static final String INTERNAL_TOKEN = "test-internal-token-value";

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders
                .standaloneSetup(new CatalogController(), new InternalCatalogController())
                .setControllerAdvice(new GlobalExceptionHandler())
                .addFilters(new InternalTokenAuthFilter(INTERNAL_TOKEN))
                .build();
    }

    @Test
    void catalogEndpointWithoutInternalTokenReturns403Bypass() throws Exception {
        mockMvc.perform(get("/api/v1/catalog/ping"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN_BYPASS"));
    }

    @Test
    void catalogEndpointWithTokenAndIdentityReturnsApiResponse() throws Exception {
        mockMvc.perform(get("/api/v1/catalog/ping")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", "customer-1")
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.service").value("commerce-service"))
                .andExpect(jsonPath("$.data.userId").value("customer-1"))
                .andExpect(jsonPath("$.data.role").value("CUSTOMER"));
    }

    @Test
    void internalVerifyItemsRequiresInternalToken() throws Exception {
        mockMvc.perform(post("/internal/catalog/verify-items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[1,2,3]}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN_BYPASS"));

        mockMvc.perform(post("/internal/catalog/verify-items")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"items\":[1,2,3]}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.itemCount").value(3));
    }
}
