package com.homesos247.user.shift.service;

import com.homesos247.user.shift.dto.ShiftDtos.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public interface ShiftService {
    List<WorkShiftResponse> registerShifts(UUID staffUserId, RegisterShiftsRequest req);
    List<WorkShiftResponse> listMyShifts(UUID staffUserId, LocalDate fromDate, LocalDate toDate);
    void cancelShift(UUID staffUserId, UUID shiftId);
    CheckinResponse checkInWithSelfie(UUID staffUserId, byte[] rawSelfieBytes, Instant now);
    CheckinResponse checkOut(UUID staffUserId, Instant now);
    CoveringStaffResponse findCoveringStaff(
            Instant start, Instant end, List<UUID> candidateStaffIds, boolean requireCheckedIn);
}
