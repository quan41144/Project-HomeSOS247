package com.homesos247.user.consent.controller;

import com.homesos247.common.dto.ApiResponse;
import com.homesos247.common.enums.ConsentType;
import com.homesos247.user.consent.dto.ConsentDtos.*;
import com.homesos247.user.consent.service.ConsentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequiredArgsConstructor
public class ConsentController {

    private final ConsentService consentService;

    @GetMapping("/api/v1/consents")
    public ApiResponse<List<ConsentResponse>> listMine(
            Authentication auth,
            @RequestParam(defaultValue = "false") boolean activeOnly) {
        return ApiResponse.ok("OK", consentService.listMyConsents(UUID.fromString(auth.getName()), activeOnly));
    }

    @PostMapping("/api/v1/consents")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ConsentResponse> accept(
            Authentication auth,
            @Valid @RequestBody AcceptConsentRequest req) {
        return ApiResponse.ok("Đã ghi nhận đồng ý xử lý dữ liệu",
                consentService.accept(UUID.fromString(auth.getName()), req));
    }

    @PostMapping("/api/v1/consents/{consentType}/revoke")
    public ApiResponse<Void> revoke(Authentication auth, @PathVariable ConsentType consentType) {
        consentService.revoke(UUID.fromString(auth.getName()), consentType);
        return ApiResponse.ok("Đã thu hồi đồng ý " + consentType, null);
    }

    /** Endpoint nội bộ cho commerce-service kiểm tra ONE_TIME_LOCATION / FIELD_PHOTO */
    @GetMapping("/internal/consents/status")
    public ApiResponse<ConsentStatusResponse> checkInternal(
            @RequestParam UUID userId,
            @RequestParam ConsentType consentType) {
        return ApiResponse.ok("OK", consentService.checkStatus(userId, consentType));
    }
}
