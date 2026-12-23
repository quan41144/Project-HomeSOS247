package com.homesos247.user.privacy.service.impl;

import com.homesos247.common.enums.Role;
import com.homesos247.user.address.repository.CustomerAddressRepository;
import com.homesos247.user.auth.entity.User;
import com.homesos247.user.auth.repository.RefreshTokenRepository;
import com.homesos247.user.auth.repository.UserRepository;
import com.homesos247.user.consent.repository.UserConsentRepository;
import com.homesos247.user.privacy.dto.PrivacyDtos.*;
import com.homesos247.user.privacy.service.PrivacyService;
import com.homesos247.user.shift.repository.WorkShiftRepository;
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
    private final UserConsentRepository userConsentRepository;
    private final CustomerAddressRepository customerAddressRepository;
    private final StaffProfileRepository staffProfileRepository;
    private final WorkShiftRepository workShiftRepository;
    private final CccdTempPhotoStorage cccdTempPhotoStorage;
    private final AvatarPhotoStorage avatarPhotoStorage;
    private final PasswordEncoder passwordEncoder;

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

        int revokedTokens = refreshTokenRepository.revokeAllActiveByUserId(userId, now);
        int revokedConsents = userConsentRepository.revokeAllActiveByUserId(userId, now);
        int deletedAddresses = customerAddressRepository.deleteAllByUserId(userId);

        int cancelledFutureShifts = 0;
        Optional<StaffProfile> staffProfileOpt = staffProfileRepository.findById(userId);
        if (staffProfileOpt.isPresent()) {
            StaffProfile profile = staffProfileOpt.get();
            cancelledFutureShifts = workShiftRepository.cancelAllScheduledByStaffUserId(userId);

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
        user.setFullName(DELETED_FULL_NAME);
        user.setPasswordHash(DELETED_PASSWORD_SENTINEL);
        user.setActive(false);
        user.setMustChangePassword(false);
        userRepository.save(user);

        String auditReason = (reason == null || reason.isBlank()) ? "USER_REQUEST" : reason.trim();
        log.warn("AUDIT_EVENT action=ANONYMIZE_USER actorId={} targetUserId={} role={} reason={}",
                actorId, userId, user.getRole(), auditReason);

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
