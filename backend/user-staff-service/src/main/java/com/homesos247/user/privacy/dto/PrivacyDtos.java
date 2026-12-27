package com.homesos247.user.privacy.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class PrivacyDtos {
    private PrivacyDtos() {}

    public record DeleteMyAccountRequest(
            @NotBlank(message = "Bắt buộc nhập mật khẩu hiện tại để xác nhận xóa tài khoản")
            String currentPassword,
            @Size(max = 300, message = "Lý do không được vượt quá 300 ký tự")
            String reason
    ) {
        @Override
        public String toString() {
            return "DeleteMyAccountRequest[currentPassword=***, reason=" + reason + "]";
        }
    }

    public record AdminAnonymizeRequest(
            @NotBlank(message = "Bắt buộc ghi lý do ẩn danh tài khoản")
            @Size(max = 300, message = "Lý do không được vượt quá 300 ký tự")
            String reason
    ) {}

    public record AnonymizeResultResponse(
            UUID userId,
            int revokedRefreshTokens,
            int revokedConsents,
            int deletedAddresses,
            int cancelledFutureShifts,
            Instant anonymizedAt
    ) {}
}
