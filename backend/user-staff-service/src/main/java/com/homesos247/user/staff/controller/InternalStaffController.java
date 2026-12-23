package com.homesos247.user.staff.controller;

import com.homesos247.common.dto.ApiResponse;
import com.homesos247.user.staff.dto.StaffDtos.StaffDispatchProjection;
import com.homesos247.user.staff.service.StaffService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/internal/staff")
@RequiredArgsConstructor
public class InternalStaffController {

    private final StaffService staffService;

    @GetMapping("/{staffUserId}/dispatch-profile")
    public ApiResponse<StaffDispatchProjection> getDispatchProjection(@PathVariable UUID staffUserId) {
        return ApiResponse.ok("OK", staffService.getDispatchProjection(staffUserId));
    }
}
