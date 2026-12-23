package com.homesos247.user.shift.controller;

import com.homesos247.common.dto.ApiResponse;
import com.homesos247.user.shift.dto.ShiftDtos.CoveringStaffResponse;
import com.homesos247.user.shift.service.ShiftService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/internal/shifts")
@RequiredArgsConstructor
public class InternalShiftController {

    private final ShiftService shiftService;

    @GetMapping("/covering")
    public ApiResponse<CoveringStaffResponse> covering(
            @RequestParam Instant start,
            @RequestParam Instant end,
            @RequestParam(required = false) List<UUID> staffIds,
            @RequestParam(defaultValue = "true") boolean requireCheckedIn) {
        return ApiResponse.ok("OK", shiftService.findCoveringStaff(start, end, staffIds, requireCheckedIn));
    }
}
