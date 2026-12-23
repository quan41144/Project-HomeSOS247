package com.homesos247.user.shift.controller;

import com.homesos247.common.dto.ApiResponse;
import com.homesos247.user.shift.dto.ShiftDtos.*;
import com.homesos247.user.shift.service.ShiftService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/staff/me/shifts")
@PreAuthorize("hasRole('STAFF')")
@RequiredArgsConstructor
public class StaffShiftController {

    private final ShiftService shiftService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<List<WorkShiftResponse>> register(
            Authentication auth, @Valid @RequestBody RegisterShiftsRequest req) {
        return ApiResponse.ok("Đăng ký ca trực thành công",
                shiftService.registerShifts(UUID.fromString(auth.getName()), req));
    }

    @GetMapping
    public ApiResponse<List<WorkShiftResponse>> listMine(
            Authentication auth,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate) {
        return ApiResponse.ok("OK",
                shiftService.listMyShifts(UUID.fromString(auth.getName()), fromDate, toDate));
    }

    @DeleteMapping("/{shiftId}")
    public ApiResponse<Void> cancel(Authentication auth, @PathVariable UUID shiftId) {
        shiftService.cancelShift(UUID.fromString(auth.getName()), shiftId);
        return ApiResponse.ok("Đã hủy ca trực", null);
    }

    @PostMapping(value = "/check-in", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<CheckinResponse> checkIn(
            Authentication auth, @RequestPart("selfie") MultipartFile selfie) throws IOException {
        return ApiResponse.ok("Check-in ca trực thành công",
                shiftService.checkInWithSelfie(UUID.fromString(auth.getName()), selfie.getBytes(), Instant.now()));
    }

    @PostMapping("/check-out")
    public ApiResponse<CheckinResponse> checkOut(Authentication auth) {
        return ApiResponse.ok("Check-out ca trực thành công",
                shiftService.checkOut(UUID.fromString(auth.getName()), Instant.now()));
    }
}
