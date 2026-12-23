package com.homesos247.user.auth.service;

import com.homesos247.user.auth.dto.AuthDtos.*;

import java.util.UUID;

public interface AuthService {
    AuthResponse register(RegisterRequest req);
    AuthResponse login(LoginRequest req);
    AuthResponse refresh(RefreshRequest req);
    void logout(UUID currentUserId, LogoutRequest req);
    AuthResponse changePassword(UUID currentUserId, ChangePasswordRequest req);
    UserSummary getMe(UUID currentUserId);
}
