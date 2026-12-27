package com.homesos247.user.privacy.dto;

import com.homesos247.user.privacy.dto.PrivacyDtos.DeleteMyAccountRequest;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PrivacyDtoRedactionTest {

    @Test
    void deleteMyAccountRequestToStringNeverLeaksCurrentPassword() {
        String rendered = new DeleteMyAccountRequest("MySecretPass!123", "Không dùng nữa").toString();
        assertFalse(rendered.contains("MySecretPass!123"));
        assertTrue(rendered.contains("currentPassword=***"));
    }
}
