package com.homesos247.user.auth.controller;

import com.homesos247.common.dto.ApiResponse;
import com.homesos247.user.auth.dto.AuthDtos.*;
import com.homesos247.user.auth.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<AuthResponse> register(@Valid @RequestBody RegisterRequest req) {
        return ApiResponse.ok("Đăng ký thành công", authService.register(req));
    }

    @PostMapping("/login")
    public ApiResponse<AuthResponse> login(@Valid @RequestBody LoginRequest req) {
        return ApiResponse.ok("Đăng nhập thành công", authService.login(req));
    }

    @PostMapping("/refresh")
    public ApiResponse<AuthResponse> refresh(@Valid @RequestBody RefreshRequest req) {
        return ApiResponse.ok("Làm mới phiên thành công", authService.refresh(req));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(Authentication auth, @Valid @RequestBody LogoutRequest req) {
        authService.logout(UUID.fromString(auth.getName()), req);
        return ApiResponse.ok("Đăng xuất thành công", null);
    }

    @PostMapping("/change-password")
    public ApiResponse<AuthResponse> changePassword(
            Authentication auth, @Valid @RequestBody ChangePasswordRequest req) {
        return ApiResponse.ok("Đổi mật khẩu thành công",
                authService.changePassword(UUID.fromString(auth.getName()), req));
    }

    @GetMapping("/me")
    public ApiResponse<UserSummary> me(Authentication auth) {
        return ApiResponse.ok("OK", authService.getMe(UUID.fromString(auth.getName())));
    }
}
