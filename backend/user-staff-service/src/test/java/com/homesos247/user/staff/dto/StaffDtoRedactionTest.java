package com.homesos247.user.staff.dto;

import com.homesos247.user.staff.dto.StaffDtos.CreateStaffResponse;
import com.homesos247.user.staff.dto.StaffDtos.RevealCccdResponse;
import com.homesos247.user.staff.dto.StaffDtos.SubmitCccdRequest;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StaffDtoRedactionTest {

    @Test
    void sensitiveStaffDtosNeverExposeSecretsInToString() {
        String cccd = "001206012345";
        String tempPassword = "TempSecretPass12";

        String submit = new SubmitCccdRequest(cccd).toString();
        assertFalse(submit.contains(cccd));
        assertTrue(submit.contains("cccdNumber=***"));

        String reveal = new RevealCccdResponse(UUID.randomUUID(), "KTV-ABC123", cccd, Instant.now()).toString();
        assertFalse(reveal.contains(cccd));
        assertTrue(reveal.contains("cccdNumber=***"));

        String created = new CreateStaffResponse(UUID.randomUUID(), "0912345678", "KTV-ABC123", tempPassword).toString();
        assertFalse(created.contains(tempPassword));
        assertTrue(created.contains("initialPassword=***"));
    }
}
