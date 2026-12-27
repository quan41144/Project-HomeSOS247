package com.homesos247.user.privacy.service.impl;

import com.homesos247.common.enums.Role;
import com.homesos247.user.address.repository.CustomerAddressRepository;
import com.homesos247.user.audit.service.AuditLogService;
import com.homesos247.user.auth.SessionConstants;
import com.homesos247.user.auth.entity.SessionStatus;
import com.homesos247.user.auth.entity.User;
import com.homesos247.user.auth.repository.DeviceSessionRepository;
import com.homesos247.user.auth.repository.EmailVerificationRepository;
import com.homesos247.user.auth.repository.RefreshTokenRepository;
import com.homesos247.user.auth.repository.UserRepository;
import com.homesos247.user.consent.repository.UserConsentRepository;
import com.homesos247.user.privacy.dto.PrivacyDtos.*;
import com.homesos247.user.privacy.service.PrivacyService;
import com.homesos247.user.shift.entity.ShiftCheckin;
import com.homesos247.user.shift.repository.ShiftCheckinRepository;
import com.homesos247.user.shift.repository.WorkShiftRepository;
import com.homesos247.user.shift.service.SelfiePhotoStorage;
import com.homesos247.user.staff.entity.EmploymentStatus;
import com.homesos247.user.staff.entity.StaffProfile;
import com.homesos247.user.staff.repository.StaffProfileRepository;
import com.homesos247.user.staff.service.AvatarPhotoStorage;
import com.homesos247.user.staff.service.CccdTempPhotoStorage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class PrivacyServiceImpl implements PrivacyService {

    public static final String DELETED_PASSWORD_SENTINEL = "!DELETED_ACCOUNT!";
    public static final String ANONYMIZED_CCCD_SENTINEL = "!ANONYMIZED!";
    private static final String ANONYMIZED_MASKED_CCCD = "************";
    private static final String DELETED_FULL_NAME = "Người dùng đã xóa";

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final DeviceSessionRepository deviceSessionRepository;
    private final EmailVerificationRepository emailVerificationRepository;
    private final UserConsentRepository userConsentRepository;
    private final CustomerAddressRepository customerAddressRepository;
    private final StaffProfileRepository staffProfileRepository;
    private final WorkShiftRepository workShiftRepository;
    private final ShiftCheckinRepository shiftCheckinRepository;
    private final CccdTempPhotoStorage cccdTempPhotoStorage;
    private final AvatarPhotoStorage avatarPhotoStorage;
    private final SelfiePhotoStorage selfiePhotoStorage;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    @Override
    @Transactional
    public AnonymizeResultResponse deleteMyCustomerAccount(UUID currentUserId, DeleteMyAccountRequest req) {
        User user = userRepository.findById(currentUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy người dùng"));

        if (user.getRole() != Role.CUSTOMER) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Chỉ khách hàng mới được tự xóa tài khoản; nhân sự nội bộ vui lòng liên hệ quản trị viên");
        }
        if (DELETED_PASSWORD_SENTINEL.equals(user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.GONE, "Tài khoản đã được xóa trước đó");
        }
        if (!passwordEncoder.matches(req.currentPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Mật khẩu hiện tại không đúng");
        }

        return performAnonymization(currentUserId, user, req.reason());
    }

    @Override
    @Transactional
    public AnonymizeResultResponse anonymizeUserByAdmin(
            UUID adminUserId, UUID targetUserId, AdminAnonymizeRequest req) {
        if (adminUserId.equals(targetUserId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Không thể tự xóa tài khoản quản trị đang dùng");
        }

        User user = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy người dùng"));

        if (user.getRole() == Role.ADMIN) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Không được phép ẩn danh tài khoản ADMIN");
        }
        if (DELETED_PASSWORD_SENTINEL.equals(user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.GONE, "Tài khoản đã được ẩn danh trước đó");
        }

        return performAnonymization(adminUserId, user, req.reason());
    }

    private AnonymizeResultResponse performAnonymization(UUID actorId, User user, String reason) {
        Instant now = Instant.now();
        UUID userId = user.getId();

        int revokedTokens = refreshTokenRepository.revokeAllActiveByUserId(
                userId, now, SessionConstants.PRIVACY_DELETED);
        deviceSessionRepository.revokeAllActiveByUserId(
                userId, SessionStatus.ACTIVE, SessionStatus.REVOKED, now, SessionConstants.PRIVACY_DELETED);
        int revokedConsents = userConsentRepository.revokeAllActiveByUserId(userId, now);
        int deletedAddresses = customerAddressRepository.deleteAllByUserId(userId);
        int deletedEmailVerifications = emailVerificationRepository.deleteAllByUserId(userId);

        int cancelledFutureShifts = 0;
        int purgedSelfies = 0;
        Optional<StaffProfile> staffProfileOpt = staffProfileRepository.findById(userId);
        if (staffProfileOpt.isPresent()) {
            StaffProfile profile = staffProfileOpt.get();
            cancelledFutureShifts = workShiftRepository.cancelAllScheduledByStaffUserId(userId);

            // Quyền xóa dữ liệu cá nhân: xóa ngay ảnh Selfie check-in thay vì chờ 90 ngày.
            // Nếu storage lỗi tạm thời, giữ URL + đặt retentionExpiresAt=now để job dọn thử lại ngay.
            List<ShiftCheckin> checkins = shiftCheckinRepository.findByStaffProfileUserId(userId);
            if (!checkins.isEmpty()) {
                for (ShiftCheckin c : checkins) {
                    if (c.getSelfiePhotoUrl() == null
                            || ShiftCheckin.PURGED_URL_SENTINEL.equals(c.getSelfiePhotoUrl())
                            || ShiftCheckin.PURGED_ANONYMIZED_SENTINEL.equals(c.getSelfiePhotoUrl())) {
                        continue;
                    }
                    c.setRetentionExpiresAt(now);
                    if (selfiePhotoStorage.deleteByRelativeUrl(c.getSelfiePhotoUrl())) {
                        c.setSelfiePhotoUrl(ShiftCheckin.PURGED_ANONYMIZED_SENTINEL);
                        purgedSelfies++;
                    }
                }
                shiftCheckinRepository.saveAll(checkins);
            }

            cccdTempPhotoStorage.deleteAllForStaff(userId);

            String oldAvatarUrl = profile.getAvatarUrl();
            if (oldAvatarUrl != null && !oldAvatarUrl.isBlank()) {
                avatarPhotoStorage.deleteByUrl(oldAvatarUrl);
            }

            profile.setAvatarUrl(null);
            profile.setCccdEncrypted(ANONYMIZED_CCCD_SENTINEL);
            profile.setCccdHmac("DEL_" + userId);
            profile.setCccdMasked(ANONYMIZED_MASKED_CCCD);
            profile.setEmploymentStatus(EmploymentStatus.TERMINATED);
            staffProfileRepository.save(profile);
        }

        user.setPhoneNumber(buildAnonymizedPhone(userId));
        user.setEmail(null);
        user.setEmailVerified(false);
        user.setEmailVerifiedAt(null);
        user.setFullName(DELETED_FULL_NAME);
        user.setPasswordHash(DELETED_PASSWORD_SENTINEL);
        user.setActive(false);
        user.setMustChangePassword(false);
        userRepository.save(user);

        String auditReason = (reason == null || reason.isBlank()) ? "USER_REQUEST" : reason.trim();
        Map<String, Object> auditMeta = new LinkedHashMap<>();
        auditMeta.put("reason", auditReason);
        auditMeta.put("revokedRefreshTokens", revokedTokens);
        auditMeta.put("revokedConsents", revokedConsents);
        auditMeta.put("deletedAddresses", deletedAddresses);
        auditMeta.put("cancelledFutureShifts", cancelledFutureShifts);
        auditMeta.put("purgedSelfies", purgedSelfies);
        String actorRole = actorId.equals(userId) ? Role.CUSTOMER.name() : Role.ADMIN.name();
        auditLogService.record(
                actorId, actorRole, "ANONYMIZE_USER", user.getRole().name(), userId.toString(), auditMeta);

        return new AnonymizeResultResponse(
                userId,
                revokedTokens,
                revokedConsents,
                deletedAddresses,
                cancelledFutureShifts,
                now
        );
    }

    private static String buildAnonymizedPhone(UUID userId) {
        String compact = userId.toString().replace("-", "");
        return "DEL_" + compact.substring(0, 16);
    }
}
