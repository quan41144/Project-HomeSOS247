package com.homesos247.user.consent.dto;

import com.homesos247.common.enums.ConsentType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class ConsentDtos {
    private ConsentDtos() {}

    public record AcceptConsentRequest(
            @NotNull(message = "consentType không được để trống") ConsentType consentType,
            @NotBlank(message = "policyVersion không được để trống") @Size(max = 50) String policyVersion
    ) {}

    public record ConsentResponse(
            UUID id,
            ConsentType consentType,
            String policyVersion,
            Instant acceptedAt,
            Instant revokedAt,
            boolean active
    ) {}

    public record ConsentStatusResponse(
            UUID userId,
            ConsentType consentType,
            boolean granted,
            String policyVersion,
            Instant acceptedAt
    ) {}
}
