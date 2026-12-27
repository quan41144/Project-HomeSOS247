package com.homesos247.user.auth.controller;

import com.homesos247.common.dto.ApiResponse;
import com.homesos247.user.auth.dto.AuthDtos.SessionValidationResponse;
import com.homesos247.user.auth.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/** Endpoint nội bộ để api-gateway kiểm tra trạng thái phiên theo thời gian thực. */
@RestController
@RequestMapping("/internal/auth/sessions")
@RequiredArgsConstructor
public class InternalSessionController {

    private final AuthService authService;

    @GetMapping("/{sessionId}/validate")
    public ApiResponse<SessionValidationResponse> validate(
            @PathVariable UUID sessionId,
            @RequestParam UUID userId) {
        return ApiResponse.ok("OK", authService.validateSession(sessionId, userId));
    }
}
