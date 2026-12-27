package com.homesos247.user.auth.controller;

import com.homesos247.common.dto.ApiResponse;
import com.homesos247.user.auth.dto.AuthDtos.*;
import com.homesos247.user.auth.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private static final String HEADER_SESSION_ID = "X-Session-Id";
    private static final String HEADER_DEVICE_ID = "X-Device-Id";
    private static final String HEADER_DEVICE_NAME = "X-Device-Name";
    private static final String HEADER_DEVICE_PLATFORM = "X-Device-Platform";

    private final AuthService authService;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<RegisterResponse> register(@Valid @RequestBody RegisterRequest req) {
        return ApiResponse.ok(
                "Đăng ký thành công. Vui lòng kiểm tra email để lấy mã xác minh (hiệu lực 10 phút)",
                authService.register(req));
    }

    @PostMapping("/verify-email")
    public ApiResponse<Void> verifyEmail(@Valid @RequestBody VerifyEmailRequest req) {
        authService.verifyEmail(req);
        return ApiResponse.ok("Xác minh email thành công, bạn có thể đăng nhập", null);
    }

    @PostMapping("/resend-verification")
    public ApiResponse<Void> resendVerification(@Valid @RequestBody ResendVerificationRequest req) {
        authService.resendVerification(req);
        return ApiResponse.ok(
                "Nếu email hợp lệ và chưa được xác minh, mã xác minh mới đã được gửi", null);
    }

    @PostMapping("/login")
    public ApiResponse<AuthResponse> login(
            @Valid @RequestBody LoginRequest req, HttpServletRequest request) {
        return ApiResponse.ok("Đăng nhập thành công",
                authService.login(req, resolveDeviceInfo(request)));
    }

    @PostMapping("/refresh")
    public ApiResponse<AuthResponse> refresh(@Valid @RequestBody RefreshRequest req) {
        return ApiResponse.ok("Làm mới phiên thành công", authService.refresh(req));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(
            Authentication auth, HttpServletRequest request, @Valid @RequestBody LogoutRequest req) {
        authService.logout(UUID.fromString(auth.getName()), parseUuid(safeHeader(request, HEADER_SESSION_ID)), req);
        return ApiResponse.ok("Đăng xuất thành công", null);
    }

    @PostMapping("/change-password")
    public ApiResponse<AuthResponse> changePassword(
            Authentication auth,
            HttpServletRequest request,
            @Valid @RequestBody ChangePasswordRequest req) {
        return ApiResponse.ok("Đổi mật khẩu thành công",
                authService.changePassword(
                        UUID.fromString(auth.getName()),
                        parseUuid(safeHeader(request, HEADER_SESSION_ID)),
                        req,
                        resolveDeviceInfo(request)));
    }

    @GetMapping("/me")
    public ApiResponse<UserSummary> me(Authentication auth) {
        return ApiResponse.ok("OK", authService.getMe(UUID.fromString(auth.getName())));
    }

    /** Danh sách thiết bị / phiên đăng nhập của tài khoản (gồm phiên hiện tại và lịch sử). */
    @GetMapping("/devices")
    public ApiResponse<List<DeviceSessionResponse>> devices(
            Authentication auth, HttpServletRequest request) {
        return ApiResponse.ok("OK", authService.listDevices(
                UUID.fromString(auth.getName()),
                parseUuid(safeHeader(request, HEADER_SESSION_ID))));
    }

    /** Đăng xuất khỏi một thiết bị/phiên cụ thể của chính tài khoản. */
    @PostMapping("/devices/{sessionId}/logout")
    public ApiResponse<Void> logoutDevice(
            Authentication auth, @PathVariable UUID sessionId) {
        authService.logoutDevice(UUID.fromString(auth.getName()), sessionId);
        return ApiResponse.ok("Đã đăng xuất khỏi thiết bị", null);
    }

    private DeviceInfo resolveDeviceInfo(HttpServletRequest request) {
        String forwardedFor = request.getHeader("X-Forwarded-For");
        String ip = (forwardedFor != null && !forwardedFor.isBlank())
                ? forwardedFor.split(",")[0].trim()
                : request.getRemoteAddr();
        return new DeviceInfo(
                safeHeader(request, HEADER_DEVICE_ID),
                safeHeader(request, HEADER_DEVICE_NAME),
                safeHeader(request, HEADER_DEVICE_PLATFORM),
                request.getHeader("User-Agent"),
                ip
        );
    }

    private String safeHeader(HttpServletRequest request, String name) {
        String value = request.getHeader(name);
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    private UUID parseUuid(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return UUID.fromString(value.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
