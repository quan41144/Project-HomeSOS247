package com.homesos247.user.address.dto;

import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.UUID;

public final class AddressDtos {
    private AddressDtos() {}

    public record ServiceZoneResponse(Integer id, String code, String name, boolean active) {}

    public record WardResponse(
            Integer id,
            String code,
            String name,
            String oldDistrictLabel,
            Integer zoneId,
            String zoneCode,
            String zoneName
    ) {}

    public record UpsertAddressRequest(
            @NotNull(message = "wardId không được để trống") Integer wardId,
            @NotBlank(message = "Địa chỉ chi tiết không được để trống") @Size(max = 500) String streetDetail,
            @NotBlank(message = "Tên người nhận không được để trống") @Size(max = 150) String recipientName,
            @NotBlank @Pattern(regexp = "^0\\d{9}$", message = "SĐT người nhận gồm 10 chữ số bắt đầu bằng 0")
            String recipientPhone,
            boolean isDefault
    ) {}

    public record AddressResponse(
            UUID id,
            Integer wardId,
            String wardName,
            String oldDistrictLabel,
            Integer zoneId,
            String zoneCode,
            String zoneName,
            String streetDetail,
            String recipientName,
            String recipientPhone,
            boolean isDefault,
            Instant createdAt
    ) {}
}
