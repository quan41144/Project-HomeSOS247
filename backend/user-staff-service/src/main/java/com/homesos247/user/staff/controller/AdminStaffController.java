package com.homesos247.user.staff.controller;

import com.homesos247.common.dto.ApiResponse;
import com.homesos247.user.staff.dto.StaffDtos.*;
import com.homesos247.user.staff.entity.CccdPhotoSide;
import com.homesos247.user.staff.entity.CccdStatus;
import com.homesos247.user.staff.entity.EmploymentStatus;
import com.homesos247.user.staff.service.StaffService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/staff")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminStaffController {

    private final StaffService staffService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<CreateStaffResponse> create(@Valid @RequestBody CreateStaffRequest req) {
        return ApiResponse.ok(
                "Đã tạo tài khoản kỹ thuật viên với mật khẩu tạm (thợ phải đổi lần đầu và tự khai hồ sơ)",
                staffService.createStaff(req));
    }

    @GetMapping
    public ApiResponse<List<StaffProfileResponse>> list(
            @RequestParam(required = false) CccdStatus cccdStatus,
            @RequestParam(required = false) EmploymentStatus employmentStatus) {
        return ApiResponse.ok("OK", staffService.listStaff(cccdStatus, employmentStatus));
    }

    @GetMapping("/{staffUserId}")
    public ApiResponse<StaffProfileResponse> getOne(@PathVariable UUID staffUserId) {
        return ApiResponse.ok("OK", staffService.getProfile(staffUserId));
    }

    @PutMapping("/{staffUserId}")
    public ApiResponse<StaffProfileResponse> update(
            @PathVariable UUID staffUserId, @Valid @RequestBody UpdateStaffRequest req) {
        return ApiResponse.ok("Cập nhật hồ sơ thợ thành công", staffService.updateStaff(staffUserId, req));
    }

    @PostMapping(value = "/{staffUserId}/avatar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<StaffProfileResponse> uploadStaffAvatar(
            @PathVariable UUID staffUserId,
            @RequestPart("file") MultipartFile file) throws IOException {
        return ApiResponse.ok(
                "Cập nhật ảnh đại diện kỹ thuật viên thành công",
                staffService.updateAvatar(staffUserId, file.getBytes()));
    }

    @PostMapping("/{staffUserId}/cccd/reveal")
    public ApiResponse<RevealCccdResponse> revealCccd(
            Authentication auth,
            @PathVariable UUID staffUserId,
            @Valid @RequestBody RevealCccdRequest req) {
        return ApiResponse.ok("OK",
                staffService.revealCccd(UUID.fromString(auth.getName()), staffUserId, req));
    }

    @GetMapping(value = "/{staffUserId}/cccd/photos/{side}", produces = MediaType.IMAGE_JPEG_VALUE)
    public ResponseEntity<byte[]> viewTempCccdPhoto(
            Authentication auth,
            @PathVariable UUID staffUserId,
            @PathVariable CccdPhotoSide side) {
        byte[] jpeg = staffService.getDecryptedTempCccdPhoto(UUID.fromString(auth.getName()), staffUserId, side);
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .contentType(MediaType.IMAGE_JPEG)
                .body(jpeg);
    }

    @PostMapping("/{staffUserId}/cccd/review")
    public ApiResponse<StaffProfileResponse> reviewCccd(
            Authentication auth,
            @PathVariable UUID staffUserId,
            @Valid @RequestBody ReviewCccdRequest req) {
        return ApiResponse.ok("Đã cập nhật kết quả duyệt CCCD và xóa ảnh tạm",
                staffService.reviewCccd(UUID.fromString(auth.getName()), staffUserId, req));
    }

    @PostMapping("/{staffUserId}/lock")
    public ApiResponse<StaffProfileResponse> lock(
            Authentication auth,
            @PathVariable UUID staffUserId,
            @Valid @RequestBody LockStaffRequest req) {
        return ApiResponse.ok("Đã khóa tài khoản thợ và thu hồi toàn bộ phiên đăng nhập",
                staffService.lockStaff(UUID.fromString(auth.getName()), staffUserId, req));
    }

    @PostMapping("/{staffUserId}/unlock")
    public ApiResponse<StaffProfileResponse> unlock(
            Authentication auth, @PathVariable UUID staffUserId) {
        return ApiResponse.ok("Đã mở khóa tài khoản thợ",
                staffService.unlockStaff(UUID.fromString(auth.getName()), staffUserId));
    }
}
