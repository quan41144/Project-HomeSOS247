package com.homesos247.user.auth.service;

import com.homesos247.user.auth.dto.AuthDtos.*;

import java.util.List;
import java.util.UUID;

public interface AuthService {
    RegisterResponse register(RegisterRequest req);
    void verifyEmail(VerifyEmailRequest req);
    void resendVerification(ResendVerificationRequest req);
    AuthResponse login(LoginRequest req, DeviceInfo device);
    AuthResponse refresh(RefreshRequest req);
    void logout(UUID currentUserId, UUID currentSessionId, LogoutRequest req);
    AuthResponse changePassword(UUID currentUserId, UUID currentSessionId, ChangePasswordRequest req, DeviceInfo device);
    UserSummary getMe(UUID currentUserId);
    List<DeviceSessionResponse> listDevices(UUID currentUserId, UUID currentSessionId);
    void logoutDevice(UUID currentUserId, UUID targetSessionId);
    SessionValidationResponse validateSession(UUID sessionId, UUID userId);
}
