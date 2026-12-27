package com.homesos247.user.address;

import com.homesos247.user.address.controller.CustomerAddressController;
import com.homesos247.user.address.service.CustomerAddressService;
import com.homesos247.user.config.GlobalExceptionHandler;
import com.homesos247.user.config.SecurityConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig(classes = CustomerAddressControllerSecurityTest.TestWebConfig.class)
@TestPropertySource(properties = "app.security.internal-service-token=test-internal-token-2026")
class CustomerAddressControllerSecurityTest {

    @Configuration
    @EnableWebMvc
    @Import({SecurityConfig.class, CustomerAddressController.class, GlobalExceptionHandler.class})
    static class TestWebConfig {}

    @Autowired
    private WebApplicationContext wac;

    @MockitoBean
    private CustomerAddressService addressService;

    private MockMvc mockMvc;
    private static final String INTERNAL_TOKEN = "test-internal-token-2026";
    private final UUID actorId = UUID.randomUUID();

    @BeforeEach
    void setup() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(wac).apply(springSecurity()).build();
    }

    @Test
    void bypassWithoutInternalToken_returns403() throws Exception {
        mockMvc.perform(get("/api/v1/addresses")
                        .header("X-User-Id", actorId.toString())
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN_BYPASS"));
    }

    @Test
    void staffCallingAddressBook_returns403() throws Exception {
        mockMvc.perform(get("/api/v1/addresses")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", actorId.toString())
                        .header("X-User-Role", "STAFF"))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminCallingAddressBook_returns403() throws Exception {
        mockMvc.perform(get("/api/v1/addresses")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", actorId.toString())
                        .header("X-User-Role", "ADMIN"))
                .andExpect(status().isForbidden());
    }

    @Test
    void customerCallingAddressBook_returns200() throws Exception {
        when(addressService.listMine(actorId)).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/addresses")
                        .header("X-Internal-Token", INTERNAL_TOKEN)
                        .header("X-User-Id", actorId.toString())
                        .header("X-User-Role", "CUSTOMER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        verify(addressService).listMine(actorId);
    }

    @Test
    void internalAddressLookup_allowsServiceCallerWithInternalToken() throws Exception {
        UUID addressId = UUID.randomUUID();
        when(addressService.getById(actorId, addressId)).thenReturn(null);

        mockMvc.perform(get("/internal/users/{userId}/addresses/{addressId}", actorId, addressId)
                        .header("X-Internal-Token", INTERNAL_TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
        verify(addressService).getById(actorId, addressId);
    }

    @Test
    void internalAddressLookup_withoutInternalToken_returns403() throws Exception {
        UUID addressId = UUID.randomUUID();

        mockMvc.perform(get("/internal/users/{userId}/addresses/{addressId}", actorId, addressId))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorCode").value("FORBIDDEN_BYPASS"));
    }
}
