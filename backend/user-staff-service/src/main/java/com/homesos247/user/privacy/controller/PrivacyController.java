package com.homesos247.user.privacy.controller;

import com.homesos247.common.dto.ApiResponse;
import com.homesos247.user.privacy.dto.PrivacyDtos.*;
import com.homesos247.user.privacy.service.PrivacyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/privacy")
@RequiredArgsConstructor
public class PrivacyController {

    private final PrivacyService privacyService;

    @DeleteMapping("/me")
    @PreAuthorize("hasRole('CUSTOMER')")
    public ApiResponse<AnonymizeResultResponse> deleteMyAccount(
            Authentication auth,
            @Valid @RequestBody DeleteMyAccountRequest req) {
        return ApiResponse.ok(
                "Tài khoản đã được xóa và ẩn danh dữ liệu thành công",
                privacyService.deleteMyCustomerAccount(UUID.fromString(auth.getName()), req));
    }

    @PostMapping("/admin/users/{userId}/anonymize")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<AnonymizeResultResponse> anonymizeUserByAdmin(
            Authentication auth,
            @PathVariable UUID userId,
            @Valid @RequestBody AdminAnonymizeRequest req) {
        return ApiResponse.ok(
                "Đã ẩn danh dữ liệu người dùng và thu hồi toàn bộ phiên đăng nhập",
                privacyService.anonymizeUserByAdmin(UUID.fromString(auth.getName()), userId, req));
    }
}
