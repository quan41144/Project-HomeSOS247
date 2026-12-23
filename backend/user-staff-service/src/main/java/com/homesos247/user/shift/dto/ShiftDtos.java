package com.homesos247.user.shift.dto;

import com.homesos247.common.enums.ShiftSlot;
import com.homesos247.user.shift.entity.ShiftStatus;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class ShiftDtos {
    private ShiftDtos() {}

    public record ShiftRegistrationItem(
            @NotNull LocalDate shiftDate,
            @NotNull ShiftSlot shiftSlot
    ) {}

    public record RegisterShiftsRequest(
            @NotEmpty(message = "Danh sách ca đăng ký không được trống")
            List<@Valid ShiftRegistrationItem> shifts
    ) {}

    public record WorkShiftResponse(
            UUID id,
            LocalDate shiftDate,
            ShiftSlot shiftSlot,
            Instant startAt,
            Instant endAt,
            ShiftStatus status,
            UUID checkinId
    ) {}

    public record CheckinResponse(
            UUID checkinId,
            String selfiePhotoUrl,
            Instant checkedInAt,
            Instant checkedOutAt,
            Instant retentionExpiresAt,
            List<WorkShiftResponse> linkedShifts
    ) {}

    public record CoveringStaffResponse(
            Instant windowStart,
            Instant windowEnd,
            boolean requireCheckedIn,
            List<UUID> staffIds
    ) {}
}
