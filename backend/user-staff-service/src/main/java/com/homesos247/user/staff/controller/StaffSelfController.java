package com.homesos247.user.staff.controller;

import com.homesos247.common.dto.ApiResponse;
import com.homesos247.user.staff.dto.StaffDtos.StaffProfileResponse;
import com.homesos247.user.staff.entity.CccdPhotoSide;
import com.homesos247.user.staff.service.StaffService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/staff/me")
@PreAuthorize("hasRole('STAFF')")
@RequiredArgsConstructor
public class StaffSelfController {

    private final StaffService staffService;

    @GetMapping
    public ApiResponse<StaffProfileResponse> getMyProfile(Authentication auth) {
        return ApiResponse.ok("OK", staffService.getProfile(UUID.fromString(auth.getName())));
    }

    @PostMapping(value = "/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<StaffProfileResponse> uploadMyAvatar(
            Authentication auth,
            @RequestPart("file") MultipartFile file) throws IOException {
        return ApiResponse.ok(
                "Cập nhật ảnh đại diện thành công",
                staffService.updateAvatar(UUID.fromString(auth.getName()), file.getBytes()));
    }

    @PostMapping(value = "/cccd/photos/{side}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<Void> uploadCccdPhoto(
            Authentication auth,
            @PathVariable CccdPhotoSide side,
            @RequestPart("file") MultipartFile file) throws IOException {
        staffService.uploadTempCccdPhoto(UUID.fromString(auth.getName()), side, file.getBytes());
        return ApiResponse.ok("Đã tải lên ảnh CCCD (" + side + ") vào vùng tạm mã hóa", null);
    }
}
