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

    public record CreateStaffRequest(
            @NotBlank @Pattern(regexp = "^0\\d{9}$", message = "SĐT gồm 10 chữ số bắt đầu bằng 0")
            String phoneNumber,
            @Email String email,
            @NotBlank @Size(min = 8, max = 72) String initialPassword,
            @NotBlank @Size(min = 2, max = 150) String fullName,
            @NotBlank @Size(min = 3, max = 30) String staffCode,
            @NotBlank @Size(max = 30) String level,
            @NotBlank @Pattern(regexp = "^\\d{12}$", message = "Số CCCD phải gồm đúng 12 chữ số")
            String cccdNumber,
            String avatarUrl,
            @NotEmpty(message = "Phải chọn ít nhất 1 chuyên môn thiết bị") Set<DeviceType> specialties,
            @NotEmpty(message = "Phải chọn ít nhất 1 khu vực phục vụ") Set<Integer> zoneIds
    ) {}

    public record UpdateStaffRequest(
            @NotBlank @Size(min = 2, max = 150) String fullName,
            @NotBlank @Size(max = 30) String level,
            String avatarUrl,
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
            Instant updatedAt
    ) {}

    public record RevealCccdResponse(
            UUID staffUserId,
            String staffCode,
            String cccdNumber,
            Instant revealedAt
    ) {}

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
