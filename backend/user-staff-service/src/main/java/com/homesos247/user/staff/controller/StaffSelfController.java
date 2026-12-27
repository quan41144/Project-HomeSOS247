package com.homesos247.user.staff.controller;

import com.homesos247.common.dto.ApiResponse;
import com.homesos247.user.staff.dto.StaffDtos.StaffProfileResponse;
import com.homesos247.user.staff.dto.StaffDtos.StaffSelfProfileRequest;
import com.homesos247.user.staff.dto.StaffDtos.SubmitCccdRequest;
import com.homesos247.user.staff.entity.CccdPhotoSide;
import com.homesos247.user.staff.service.StaffService;
import jakarta.validation.Valid;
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

    /** Thợ tự khai thông tin cá nhân & chuyên môn (họ tên, email, cấp bậc, chuyên môn, khu vực) */
    @PutMapping("/profile")
    public ApiResponse<StaffProfileResponse> updateMyProfile(
            Authentication auth, @Valid @RequestBody StaffSelfProfileRequest req) {
        return ApiResponse.ok(
                "Đã cập nhật hồ sơ cá nhân",
                staffService.updateMyProfile(UUID.fromString(auth.getName()), req));
    }

    /** Thợ tự nhập số CCCD — backend mã hóa AES-GCM + HMAC + mask sau khi đã đồng ý Consent CCCD */
    @PostMapping("/cccd")
    public ApiResponse<StaffProfileResponse> submitMyCccd(
            Authentication auth, @Valid @RequestBody SubmitCccdRequest req) {
        return ApiResponse.ok(
                "Đã tiếp nhận số CCCD (đã mã hóa), chờ quản trị viên duyệt",
                staffService.submitMyCccd(UUID.fromString(auth.getName()), req));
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
