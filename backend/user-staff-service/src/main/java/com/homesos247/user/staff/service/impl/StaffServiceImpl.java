package com.homesos247.user.staff.service.impl;

import com.homesos247.common.enums.ConsentType;
import com.homesos247.common.enums.DeviceType;
import com.homesos247.common.enums.Role;
import com.homesos247.user.address.entity.ServiceZone;
import com.homesos247.user.address.repository.ServiceZoneRepository;
import com.homesos247.user.audit.service.AuditLogService;
import com.homesos247.user.auth.SessionConstants;
import com.homesos247.user.auth.entity.SessionStatus;
import com.homesos247.user.auth.entity.User;
import com.homesos247.user.auth.repository.DeviceSessionRepository;
import com.homesos247.user.auth.repository.RefreshTokenRepository;
import com.homesos247.user.auth.repository.UserRepository;
import com.homesos247.user.auth.service.EmailVerificationService;
import com.homesos247.user.consent.service.ConsentService;
import com.homesos247.user.privacy.service.impl.PrivacyServiceImpl;
import com.homesos247.user.staff.dto.StaffDtos.*;
import com.homesos247.user.staff.entity.*;
import com.homesos247.user.staff.repository.StaffProfileRepository;
import com.homesos247.user.staff.repository.StaffServiceZoneRepository;
import com.homesos247.user.staff.repository.StaffSpecialtyRepository;
import com.homesos247.user.staff.service.AvatarPhotoStorage;
import com.homesos247.user.staff.service.CccdCryptoService;
import com.homesos247.user.staff.service.CccdTempPhotoStorage;
import com.homesos247.user.staff.service.StaffService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class StaffServiceImpl implements StaffService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final DeviceSessionRepository deviceSessionRepository;
    private final StaffProfileRepository staffProfileRepository;
    private final StaffSpecialtyRepository specialtyRepository;
    private final StaffServiceZoneRepository staffZoneRepository;
    private final ServiceZoneRepository serviceZoneRepository;
    private final PasswordEncoder passwordEncoder;
    private final CccdCryptoService cccdCryptoService;
    private final CccdTempPhotoStorage tempPhotoStorage;
    private final AvatarPhotoStorage avatarPhotoStorage;
    private final ConsentService consentService;
    private final AuditLogService auditLogService;
    private final EmailVerificationService emailVerificationService;

    private static final String DEFAULT_LEVEL = "LEVEL_1";
    private static final java.util.Set<String> SELF_SELECTABLE_LEVELS = java.util.Set.of("LEVEL_1", "LEVEL_2");
    private static final String TEMP_PASSWORD_ALPHABET =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
    private static final int TEMP_PASSWORD_LENGTH = 12;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    /**
     * Admin chỉ cấp tài khoản (SĐT) + mật khẩu tạm sinh ngẫu nhiên (trả về đúng 1 lần), KHÔNG nhập hộ PII/CCCD.
     * Thợ đăng nhập lần đầu -> buộc đổi mật khẩu -> tự khai hồ sơ + CCCD (mã hóa).
     */
    @Override
    @Transactional
    public CreateStaffResponse createStaff(CreateStaffRequest req) {
        String phone = req.phoneNumber().trim();
        if (userRepository.existsByPhoneNumber(phone)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Số điện thoại đã tồn tại");
        }

        String staffCode = generateStaffCode();
        String temporaryPassword = generateTemporaryPassword();

        User user = userRepository.save(User.builder()
                .phoneNumber(phone)
                .passwordHash(passwordEncoder.encode(temporaryPassword))
                .fullName(null)
                .role(Role.STAFF)
                .active(true)
                .mustChangePassword(true)
                .build());

        staffProfileRepository.save(StaffProfile.builder()
                .user(user)
                .staffCode(staffCode)
                .level(DEFAULT_LEVEL)
                .cccdStatus(CccdStatus.PENDING)
                .employmentStatus(EmploymentStatus.ACTIVE)
                .build());

        return new CreateStaffResponse(user.getId(), phone, staffCode, temporaryPassword);
    }

    private String generateTemporaryPassword() {
        StringBuilder sb = new StringBuilder(TEMP_PASSWORD_LENGTH);
        for (int i = 0; i < TEMP_PASSWORD_LENGTH; i++) {
            sb.append(TEMP_PASSWORD_ALPHABET.charAt(SECURE_RANDOM.nextInt(TEMP_PASSWORD_ALPHABET.length())));
        }
        return sb.toString();
    }

    private void requireActiveStaff(StaffProfile profile) {
        if (!profile.getUser().isActive() || profile.getEmploymentStatus() != EmploymentStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Tài khoản thợ đang bị khóa hoặc ngừng hoạt động");
        }
    }

    private String generateStaffCode() {
        for (int i = 0; i < 10; i++) {
            String candidate = "KTV-" + UUID.randomUUID().toString().replace("-", "")
                    .substring(0, 6).toUpperCase(Locale.ROOT);
            if (!staffProfileRepository.existsByStaffCode(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Không thể sinh mã kỹ thuật viên duy nhất");
    }

    @Override
    @Transactional(readOnly = true)
    public List<StaffProfileResponse> listStaff(CccdStatus cccdStatus, EmploymentStatus employmentStatus) {
        List<StaffProfile> profiles;
        if (cccdStatus != null && employmentStatus != null) {
            profiles = staffProfileRepository.findByCccdStatusAndEmploymentStatusWithUser(cccdStatus, employmentStatus);
        } else if (cccdStatus != null) {
            profiles = staffProfileRepository.findByCccdStatusWithUser(cccdStatus);
        } else if (employmentStatus != null) {
            profiles = staffProfileRepository.findByEmploymentStatusWithUser(employmentStatus);
        } else {
            profiles = staffProfileRepository.findAllWithUser();
        }
        return profiles.stream()
                .map(this::loadProfileResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public StaffProfileResponse getProfile(UUID staffUserId) {
        StaffProfile profile = staffProfileRepository.findByIdWithUser(staffUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ thợ"));
        return loadProfileResponse(profile);
    }

    /** Admin chỉ cập nhật thông tin vận hành (cấp bậc, chuyên môn, khu vực) — không sửa PII/CCCD của thợ */
    @Override
    @Transactional
    public StaffProfileResponse updateStaff(UUID staffUserId, UpdateStaffRequest req) {
        StaffProfile profile = staffProfileRepository.findByIdWithUser(staffUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ thợ"));
        List<ServiceZone> zones = loadAndValidateZones(req.zoneIds());

        profile.setLevel(req.level().trim());
        staffProfileRepository.save(profile);

        replaceMappings(profile, req.specialties(), zones);
        return buildProfileResponse(profile, new ArrayList<>(req.specialties()), zones);
    }

    /** Thợ tự khai họ tên, email, cấp bậc, chuyên môn, khu vực phục vụ */
    @Override
    @Transactional
    public StaffProfileResponse updateMyProfile(UUID staffUserId, StaffSelfProfileRequest req) {
        StaffProfile profile = staffProfileRepository.findByIdWithUser(staffUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ thợ"));
        requireActiveStaff(profile);
        User user = profile.getUser();

        String level = (req.level() == null || req.level().isBlank()) ? DEFAULT_LEVEL : req.level().trim();
        if (!SELF_SELECTABLE_LEVELS.contains(level) && !level.equals(profile.getLevel())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Kỹ thuật viên chỉ được tự chọn LEVEL_1 hoặc LEVEL_2; cấp LEVEL_3 do quản trị viên duyệt");
        }

        String email = com.homesos247.user.auth.service.impl.EmailVerificationServiceImpl
                .normalizeEmail(req.email());
        if (email == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bắt buộc nhập email hợp lệ");
        }
        boolean emailChanged = !email.equals(user.getEmail());
        if (emailChanged && userRepository.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email đã được sử dụng");
        }

        List<ServiceZone> zones = loadAndValidateZones(req.zoneIds());

        user.setFullName(req.fullName().trim());
        if (emailChanged) {
            user.setEmail(email);
            user.setEmailVerified(false);
            user.setEmailVerifiedAt(null);
        }
        userRepository.save(user);
        if (emailChanged) {
            // Gửi mã xác minh tới email thợ vừa khai; hồ sơ chỉ hoàn tất khi email được xác minh
            emailVerificationService.issueVerificationCode(user, email);
        }

        profile.setLevel(level);
        staffProfileRepository.save(profile);

        replaceMappings(profile, req.specialties(), zones);
        return buildProfileResponse(profile, new ArrayList<>(req.specialties()), zones);
    }

    /** Thợ tự nộp số CCCD: bắt buộc đã đồng ý Consent CCCD, mã hóa AES + HMAC + che trước khi lưu */
    @Override
    @Transactional
    public StaffProfileResponse submitMyCccd(UUID staffUserId, SubmitCccdRequest req) {
        consentService.requireActiveConsent(staffUserId, ConsentType.CCCD);

        StaffProfile profile = staffProfileRepository.findByIdWithUser(staffUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ thợ"));
        requireActiveStaff(profile);

        if (profile.getCccdStatus() == CccdStatus.APPROVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "CCCD đã được duyệt, không thể sửa");
        }

        String rawCccd = req.cccdNumber().trim();
        String cccdHmac = cccdCryptoService.computeHmac(rawCccd);
        if (!cccdHmac.equals(profile.getCccdHmac()) && staffProfileRepository.existsByCccdHmac(cccdHmac)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Số CCCD đã được đăng ký cho kỹ thuật viên khác");
        }

        profile.setCccdEncrypted(cccdCryptoService.encryptText(rawCccd));
        profile.setCccdHmac(cccdHmac);
        profile.setCccdMasked(cccdCryptoService.mask(rawCccd));
        profile.setCccdStatus(CccdStatus.PENDING);
        staffProfileRepository.save(profile);

        return loadProfileResponse(profile);
    }

    private void replaceMappings(StaffProfile profile, Set<DeviceType> specialties, List<ServiceZone> zones) {
        UUID staffUserId = profile.getUserId();
        // Xóa & flush trước khi chèn lại để tránh trùng khóa chính kép
        specialtyRepository.deleteByIdStaffUserId(staffUserId);
        staffZoneRepository.deleteByIdStaffUserId(staffUserId);
        specialtyRepository.flush();
        staffZoneRepository.flush();
        saveMappings(profile, specialties, zones);
    }

    @Override
    @Transactional
    public StaffProfileResponse updateAvatar(UUID staffUserId, byte[] rawBytes) {
        StaffProfile profile = staffProfileRepository.findByIdWithUser(staffUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ thợ"));
        requireActiveStaff(profile);

        String oldAvatarUrl = profile.getAvatarUrl();
        String newAvatarUrl = avatarPhotoStorage.saveSanitized(rawBytes);

        profile.setAvatarUrl(newAvatarUrl);
        staffProfileRepository.save(profile);

        if (oldAvatarUrl != null && !oldAvatarUrl.isBlank() && !oldAvatarUrl.equals(newAvatarUrl)) {
            avatarPhotoStorage.deleteByUrl(oldAvatarUrl);
        }

        return loadProfileResponse(profile);
    }

    /** Thợ tự tải ảnh CCCD tạm (bắt buộc đã xác nhận ConsentType.CCCD trước) */
    @Override
    @Transactional
    public void uploadTempCccdPhoto(UUID staffUserId, CccdPhotoSide side, byte[] rawBytes) {
        consentService.requireActiveConsent(staffUserId, ConsentType.CCCD);

        StaffProfile profile = staffProfileRepository.findByIdWithUser(staffUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ thợ"));
        requireActiveStaff(profile);

        if (profile.getCccdStatus() == CccdStatus.APPROVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "CCCD đã được duyệt, không cần tải ảnh mới");
        }

        tempPhotoStorage.saveEncrypted(staffUserId, side, rawBytes);
        if (profile.getCccdStatus() == CccdStatus.REJECTED) {
            profile.setCccdStatus(CccdStatus.PENDING);
            staffProfileRepository.save(profile);
        }
    }

    /** Chỉ ADMIN mới được xem ảnh CCCD tạm đã giải mã */
    @Override
    @Transactional
    public byte[] getDecryptedTempCccdPhoto(UUID adminUserId, UUID staffUserId, CccdPhotoSide side) {
        if (!staffProfileRepository.existsById(staffUserId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ thợ");
        }
        auditLogService.record(adminUserId, "ADMIN", "VIEW_CCCD_PHOTO", "STAFF",
                staffUserId.toString(), Map.of("side", side.name()));
        return tempPhotoStorage.readDecrypted(staffUserId, side);
    }

    /** Chỉ ADMIN mới được giải mã xem số CCCD gốc; bắt buộc có lý do để ghi audit */
    @Override
    @Transactional
    public RevealCccdResponse revealCccd(UUID adminUserId, UUID staffUserId, RevealCccdRequest req) {
        StaffProfile profile = staffProfileRepository.findByIdWithUser(staffUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ thợ"));

        if (PrivacyServiceImpl.ANONYMIZED_CCCD_SENTINEL.equals(profile.getCccdEncrypted())) {
            throw new ResponseStatusException(
                    HttpStatus.GONE, "Dữ liệu CCCD đã được ẩn danh theo yêu cầu xóa dữ liệu");
        }

        String plainCccd = cccdCryptoService.decryptText(profile.getCccdEncrypted());
        String reason = req.reason().trim();
        auditLogService.record(adminUserId, "ADMIN", "VIEW_CCCD", "STAFF", staffUserId.toString(),
                Map.of("staffCode", profile.getStaffCode(), "reason", reason));

        return new RevealCccdResponse(staffUserId, profile.getStaffCode(), plainCccd, Instant.now());
    }

    /** Admin duyệt APPROVED / REJECTED -> XÓA NGAY ảnh CCCD tạm trên đĩa */
    @Override
    @Transactional
    public StaffProfileResponse reviewCccd(UUID adminUserId, UUID staffUserId, ReviewCccdRequest req) {
        if (req.decision() == CccdStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quyết định duyệt chỉ nhận APPROVED hoặc REJECTED");
        }
        if (req.decision() == CccdStatus.REJECTED && (req.note() == null || req.note().isBlank())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Bắt buộc nhập lý do khi từ chối CCCD");
        }
        StaffProfile profile = staffProfileRepository.findByIdWithUser(staffUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ thợ"));
        if (profile.getCccdEncrypted() == null || profile.getCccdEncrypted().isBlank()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Thợ chưa nộp số CCCD, chưa thể duyệt");
        }
        if (req.decision() == CccdStatus.APPROVED
                && (!tempPhotoStorage.exists(staffUserId, CccdPhotoSide.FRONT)
                || !tempPhotoStorage.exists(staffUserId, CccdPhotoSide.BACK))) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "Thợ chưa tải đủ 2 ảnh CCCD mặt trước và mặt sau để duyệt");
        }

        profile.setCccdStatus(req.decision());
        staffProfileRepository.save(profile);

        // Xóa sạch cả mặt trước & mặt sau khỏi vùng tạm ngay sau khi duyệt
        tempPhotoStorage.deleteAllForStaff(staffUserId);
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("decision", req.decision().name());
        meta.put("note", req.note() == null ? "" : req.note().trim());
        auditLogService.record(adminUserId, "ADMIN", "REVIEW_CCCD", "STAFF", staffUserId.toString(), meta);

        return loadProfileResponse(profile);
    }

    /** Khóa tài khoản thợ cơ bản: is_active = false + thu hồi toàn bộ Refresh Token ngay lập tức */
    @Override
    @Transactional
    public StaffProfileResponse lockStaff(UUID adminUserId, UUID staffUserId, LockStaffRequest req) {
        StaffProfile profile = staffProfileRepository.findByIdWithUser(staffUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ thợ"));

        User user = profile.getUser();
        user.setActive(false);
        profile.setEmploymentStatus(req.terminate() ? EmploymentStatus.TERMINATED : EmploymentStatus.INACTIVE);
        userRepository.save(user);
        staffProfileRepository.save(profile);

        Instant now = Instant.now();
        int revokedCount = refreshTokenRepository.revokeAllActiveByUserId(
                staffUserId, now, SessionConstants.ADMIN_LOCKED);
        deviceSessionRepository.revokeAllActiveByUserId(
                staffUserId, SessionStatus.ACTIVE, SessionStatus.REVOKED, now, SessionConstants.ADMIN_LOCKED);
        String reason = req.reason().trim();
        Map<String, Object> meta = new LinkedHashMap<>();
        meta.put("reason", reason);
        meta.put("terminate", req.terminate());
        meta.put("revokedTokens", revokedCount);
        auditLogService.record(adminUserId, "ADMIN", "LOCK_ACCOUNT", "STAFF", staffUserId.toString(), meta);

        return loadProfileResponse(profile);
    }

    @Override
    @Transactional
    public StaffProfileResponse unlockStaff(UUID adminUserId, UUID staffUserId) {
        StaffProfile profile = staffProfileRepository.findByIdWithUser(staffUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ thợ"));

        profile.getUser().setActive(true);
        profile.setEmploymentStatus(EmploymentStatus.ACTIVE);
        userRepository.save(profile.getUser());
        staffProfileRepository.save(profile);

        auditLogService.record(adminUserId, "ADMIN", "UNLOCK_ACCOUNT", "STAFF", staffUserId.toString(), Map.of());
        return loadProfileResponse(profile);
    }

    @Override
    @Transactional(readOnly = true)
    public StaffDispatchProjection getDispatchProjection(UUID staffUserId) {
        StaffProfile p = staffProfileRepository.findByIdWithUser(staffUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ thợ"));

        List<DeviceType> specs = specialtyRepository.findByIdStaffUserId(staffUserId).stream()
                .map(s -> s.getId().getDeviceType()).toList();
        List<Integer> zoneIds = staffZoneRepository.findByStaffUserIdWithZone(staffUserId).stream()
                .map(z -> z.getZone().getId()).toList();

        return new StaffDispatchProjection(
                p.getUserId(), p.getStaffCode(), p.getUser().getFullName(), p.getAvatarUrl(),
                p.getLevel(), p.getUser().isActive(), p.getCccdStatus() == CccdStatus.APPROVED,
                p.getEmploymentStatus(), specs, zoneIds
        );
    }

    private List<ServiceZone> loadAndValidateZones(Set<Integer> zoneIds) {
        List<ServiceZone> zones = serviceZoneRepository.findAllById(zoneIds);
        if (zones.size() != zoneIds.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Có khu vực phục vụ (zoneId) không tồn tại");
        }
        return zones;
    }

    private void saveMappings(StaffProfile profile, Set<DeviceType> specialties, List<ServiceZone> zones) {
        List<StaffSpecialty> specEntities = specialties.stream()
                .map(dt -> StaffSpecialty.builder()
                        .id(new StaffSpecialtyId(profile.getUserId(), dt))
                        .staffProfile(profile)
                        .build())
                .toList();
        specialtyRepository.saveAll(specEntities);

        List<StaffServiceZone> zoneEntities = zones.stream()
                .map(z -> StaffServiceZone.builder()
                        .id(new StaffServiceZoneId(profile.getUserId(), z.getId()))
                        .staffProfile(profile)
                        .zone(z)
                        .build())
                .toList();
        staffZoneRepository.saveAll(zoneEntities);
    }

    private StaffProfileResponse loadProfileResponse(StaffProfile profile) {
        List<DeviceType> specs = specialtyRepository.findByIdStaffUserId(profile.getUserId()).stream()
                .map(s -> s.getId().getDeviceType()).toList();
        List<ServiceZone> zones = staffZoneRepository.findByStaffUserIdWithZone(profile.getUserId()).stream()
                .map(StaffServiceZone::getZone).toList();
        return buildProfileResponse(profile, specs, zones);
    }

    private StaffProfileResponse buildProfileResponse(
            StaffProfile p, List<DeviceType> specs, List<ServiceZone> zones) {
        User u = p.getUser();
        return new StaffProfileResponse(
                p.getUserId(), u.getPhoneNumber(), u.getEmail(), u.isEmailVerified(), u.getFullName(), u.isActive(),
                p.getStaffCode(), p.getAvatarUrl(), p.getLevel(),
                p.getCccdMasked(), p.getCccdStatus(), p.getEmploymentStatus(),
                tempPhotoStorage.exists(p.getUserId(), CccdPhotoSide.FRONT),
                tempPhotoStorage.exists(p.getUserId(), CccdPhotoSide.BACK),
                specs,
                zones.stream().map(z -> new ZoneSummary(z.getId(), z.getCode(), z.getName())).toList(),
                p.getCreatedAt(), p.getUpdatedAt(),
                isProfileCompleted(u, p)
        );
    }

    private boolean isProfileCompleted(User u, StaffProfile p) {
        return u.getFullName() != null && !u.getFullName().isBlank()
                && u.getEmail() != null && !u.getEmail().isBlank()
                && u.isEmailVerified()
                && p.getCccdEncrypted() != null && !p.getCccdEncrypted().isBlank();
    }
}
