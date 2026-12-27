package com.homesos247.user.staff.dto;

import com.homesos247.common.enums.DeviceType;
import com.homesos247.user.staff.entity.CccdStatus;
import com.homesos247.user.staff.entity.EmploymentStatus;
import jakarta.validation.constraints.*;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class StaffDtos {
    private StaffDtos() {}

    /**
     * Admin chỉ cấp tài khoản (SĐT) cho thợ. Mật khẩu tạm sinh ngẫu nhiên (chỉ trả về 1 lần);
     * thợ bắt buộc đổi ở lần đăng nhập đầu và tự khai hồ sơ cá nhân + CCCD (mã hóa) sau khi đồng ý Consent.
     */
    public record CreateStaffRequest(
            @NotBlank @Pattern(regexp = "^0\\d{9}$", message = "SĐT gồm 10 chữ số bắt đầu bằng 0")
            String phoneNumber
    ) {}

    public record CreateStaffResponse(
            UUID userId,
            String phoneNumber,
            String staffCode,
            String initialPassword
    ) {
        /** Mật khẩu tạm chỉ trả 1 lần cho Admin, không được in ra log/exception. */
        @Override
        public String toString() {
            return "CreateStaffResponse[userId=" + userId + ", phoneNumber=" + phoneNumber
                    + ", staffCode=" + staffCode + ", initialPassword=***]";
        }
    }

    /** Thợ tự khai thông tin cá nhân & chuyên môn (không chứa CCCD) */
    public record StaffSelfProfileRequest(
            @NotBlank @Size(min = 2, max = 150) String fullName,
            @NotBlank @Email @Size(max = 255) String email,
            @Size(max = 30) String level,
            @NotEmpty(message = "Phải chọn ít nhất 1 chuyên môn thiết bị") Set<DeviceType> specialties,
            @NotEmpty(message = "Phải chọn ít nhất 1 khu vực phục vụ") Set<Integer> zoneIds
    ) {}

    /** Thợ tự nhập số CCCD; backend mã hóa AES + HMAC + che trước khi lưu */
    public record SubmitCccdRequest(
            @NotBlank @Pattern(regexp = "^\\d{12}$", message = "Số CCCD phải gồm đúng 12 chữ số")
            String cccdNumber
    ) {
        @Override
        public String toString() {
            return "SubmitCccdRequest[cccdNumber=***]";
        }
    }

    /** Admin chỉ cập nhật thông tin vận hành (cấp bậc, chuyên môn, khu vực); không sửa PII/CCCD của thợ */
    public record UpdateStaffRequest(
            @NotBlank @Size(max = 30) String level,
            @NotEmpty Set<DeviceType> specialties,
            @NotEmpty Set<Integer> zoneIds
    ) {}

    public record ReviewCccdRequest(
            @NotNull(message = "Trạng thái duyệt không được để trống") CccdStatus decision,
            @Size(max = 500) String note
    ) {}

    public record RevealCccdRequest(
            @NotBlank(message = "Bắt buộc ghi lý do khi xem số CCCD gốc") @Size(max = 300) String reason
    ) {}

    public record LockStaffRequest(
            @NotBlank(message = "Bắt buộc ghi lý do khóa tài khoản") @Size(max = 300) String reason,
            boolean terminate
    ) {}

    public record ZoneSummary(Integer id, String code, String name) {}

    public record StaffProfileResponse(
            UUID userId,
            String phoneNumber,
            String email,
            boolean emailVerified,
            String fullName,
            boolean active,
            String staffCode,
            String avatarUrl,
            String level,
            String cccdMasked,
            CccdStatus cccdStatus,
            EmploymentStatus employmentStatus,
            boolean hasTempFrontPhoto,
            boolean hasTempBackPhoto,
            List<DeviceType> specialties,
            List<ZoneSummary> serviceZones,
            Instant createdAt,
            Instant updatedAt,
            boolean profileCompleted
    ) {}

    public record RevealCccdResponse(
            UUID staffUserId,
            String staffCode,
            String cccdNumber,
            Instant revealedAt
    ) {
        /** Số CCCD gốc đã giải mã không được xuất hiện nếu DTO bị log ngoài ý muốn. */
        @Override
        public String toString() {
            return "RevealCccdResponse[staffUserId=" + staffUserId + ", staffCode=" + staffCode
                    + ", cccdNumber=***, revealedAt=" + revealedAt + "]";
        }
    }

    /** Projection gọn cho commerce-service đồng bộ staff_dispatch_profiles (tuyệt đối không có CCCD) */
    public record StaffDispatchProjection(
            UUID staffId,
            String staffCode,
            String fullName,
            String avatarUrl,
            String level,
            boolean active,
            boolean cccdApproved,
            EmploymentStatus employmentStatus,
            List<DeviceType> specialties,
            List<Integer> zoneIds
    ) {}
}
