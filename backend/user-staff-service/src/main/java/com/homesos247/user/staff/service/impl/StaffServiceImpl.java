package com.homesos247.user.staff.service.impl;

import com.homesos247.common.enums.ConsentType;
import com.homesos247.common.enums.DeviceType;
import com.homesos247.common.enums.Role;
import com.homesos247.user.address.entity.ServiceZone;
import com.homesos247.user.address.repository.ServiceZoneRepository;
import com.homesos247.user.auth.entity.User;
import com.homesos247.user.auth.repository.RefreshTokenRepository;
import com.homesos247.user.auth.repository.UserRepository;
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

import java.time.Instant;
import java.util.*;

@Slf4j
@Service
@RequiredArgsConstructor
public class StaffServiceImpl implements StaffService {

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final StaffProfileRepository staffProfileRepository;
    private final StaffSpecialtyRepository specialtyRepository;
    private final StaffServiceZoneRepository staffZoneRepository;
    private final ServiceZoneRepository serviceZoneRepository;
    private final PasswordEncoder passwordEncoder;
    private final CccdCryptoService cccdCryptoService;
    private final CccdTempPhotoStorage tempPhotoStorage;
    private final AvatarPhotoStorage avatarPhotoStorage;
    private final ConsentService consentService;

    @Override
    @Transactional
    public StaffProfileResponse createStaff(CreateStaffRequest req) {
        String phone = req.phoneNumber().trim();
        String email = (req.email() == null || req.email().isBlank()) ? null : req.email().trim().toLowerCase();
        String staffCode = req.staffCode().trim().toUpperCase();
        String rawCccd = req.cccdNumber().trim();
        String cccdHmac = cccdCryptoService.computeHmac(rawCccd);

        if (userRepository.existsByPhoneNumber(phone)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Số điện thoại đã tồn tại");
        }
        if (email != null && userRepository.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email đã tồn tại");
        }
        if (staffProfileRepository.existsByStaffCode(staffCode)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Mã kỹ thuật viên đã tồn tại");
        }
        if (staffProfileRepository.existsByCccdHmac(cccdHmac)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Số CCCD đã được đăng ký cho kỹ thuật viên khác");
        }

        List<ServiceZone> zones = loadAndValidateZones(req.zoneIds());

        User user = userRepository.save(User.builder()
                .phoneNumber(phone)
                .email(email)
                .passwordHash(passwordEncoder.encode(req.initialPassword()))
                .fullName(req.fullName().trim())
                .role(Role.STAFF)
                .active(true)
                .mustChangePassword(true)
                .build());

        StaffProfile profile = staffProfileRepository.save(StaffProfile.builder()
                .user(user)
                .staffCode(staffCode)
                .avatarUrl(req.avatarUrl())
                .level(req.level().trim())
                .cccdEncrypted(cccdCryptoService.encryptText(rawCccd))
                .cccdHmac(cccdHmac)
                .cccdMasked(cccdCryptoService.mask(rawCccd))
                .cccdStatus(CccdStatus.PENDING)
                .employmentStatus(EmploymentStatus.ACTIVE)
                .build());

        saveMappings(profile, req.specialties(), zones);
        return buildProfileResponse(profile, new ArrayList<>(req.specialties()), zones);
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

    @Override
    @Transactional
    public StaffProfileResponse updateStaff(UUID staffUserId, UpdateStaffRequest req) {
        StaffProfile profile = staffProfileRepository.findByIdWithUser(staffUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ thợ"));
        List<ServiceZone> zones = loadAndValidateZones(req.zoneIds());

        profile.getUser().setFullName(req.fullName().trim());
        profile.setLevel(req.level().trim());
        profile.setAvatarUrl(req.avatarUrl());
        userRepository.save(profile.getUser());
        staffProfileRepository.save(profile);

        // Xóa & flush trước khi chèn lại để tránh trùng khóa chính kép
        specialtyRepository.deleteByIdStaffUserId(staffUserId);
        staffZoneRepository.deleteByIdStaffUserId(staffUserId);
        specialtyRepository.flush();
        staffZoneRepository.flush();

        saveMappings(profile, req.specialties(), zones);
        return buildProfileResponse(profile, new ArrayList<>(req.specialties()), zones);
    }

    @Override
    @Transactional
    public StaffProfileResponse updateAvatar(UUID staffUserId, byte[] rawBytes) {
        StaffProfile profile = staffProfileRepository.findByIdWithUser(staffUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ thợ"));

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
    @Transactional(readOnly = true)
    public byte[] getDecryptedTempCccdPhoto(UUID adminUserId, UUID staffUserId, CccdPhotoSide side) {
        if (!staffProfileRepository.existsById(staffUserId)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ thợ");
        }
        log.info("AUDIT_EVENT action=VIEW_CCCD_PHOTO actorId={} targetStaffId={} side={}",
                adminUserId, staffUserId, side);
        return tempPhotoStorage.readDecrypted(staffUserId, side);
    }

    /** Chỉ ADMIN mới được giải mã xem số CCCD gốc; bắt buộc có lý do để ghi audit */
    @Override
    @Transactional(readOnly = true)
    public RevealCccdResponse revealCccd(UUID adminUserId, UUID staffUserId, RevealCccdRequest req) {
        StaffProfile profile = staffProfileRepository.findByIdWithUser(staffUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ thợ"));

        if (PrivacyServiceImpl.ANONYMIZED_CCCD_SENTINEL.equals(profile.getCccdEncrypted())) {
            throw new ResponseStatusException(
                    HttpStatus.GONE, "Dữ liệu CCCD đã được ẩn danh theo yêu cầu xóa dữ liệu");
        }

        String plainCccd = cccdCryptoService.decryptText(profile.getCccdEncrypted());
        // Hook đồng bộ sang audit_logs của commerce-service ở Sprint 3
        log.warn("AUDIT_EVENT action=VIEW_CCCD actorId={} targetStaffId={} staffCode={} reason={}",
                adminUserId, staffUserId, profile.getStaffCode(), req.reason().trim());

        return new RevealCccdResponse(staffUserId, profile.getStaffCode(), plainCccd, Instant.now());
    }

    /** Admin duyệt APPROVED / REJECTED -> XÓA NGAY ảnh CCCD tạm trên đĩa */
    @Override
    @Transactional
    public StaffProfileResponse reviewCccd(UUID adminUserId, UUID staffUserId, ReviewCccdRequest req) {
        if (req.decision() == CccdStatus.PENDING) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Quyết định duyệt chỉ nhận APPROVED hoặc REJECTED");
        }
        StaffProfile profile = staffProfileRepository.findByIdWithUser(staffUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Không tìm thấy hồ sơ thợ"));

        profile.setCccdStatus(req.decision());
        staffProfileRepository.save(profile);

        // Xóa sạch cả mặt trước & mặt sau khỏi vùng tạm ngay sau khi duyệt
        tempPhotoStorage.deleteAllForStaff(staffUserId);
        log.info("AUDIT_EVENT action=REVIEW_CCCD actorId={} targetStaffId={} decision={} note={}",
                adminUserId, staffUserId, req.decision(), req.note());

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

        int revokedCount = refreshTokenRepository.revokeAllActiveByUserId(staffUserId, Instant.now());
        log.warn("AUDIT_EVENT action=LOCK_ACCOUNT actorId={} targetStaffId={} revokedTokens={} reason={}",
                adminUserId, staffUserId, revokedCount, req.reason().trim());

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

        log.info("AUDIT_EVENT action=UNLOCK_ACCOUNT actorId={} targetStaffId={}", adminUserId, staffUserId);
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
                p.getUserId(), u.getPhoneNumber(), u.getEmail(), u.getFullName(), u.isActive(),
                p.getStaffCode(), p.getAvatarUrl(), p.getLevel(),
                p.getCccdMasked(), p.getCccdStatus(), p.getEmploymentStatus(),
                tempPhotoStorage.exists(p.getUserId(), CccdPhotoSide.FRONT),
                tempPhotoStorage.exists(p.getUserId(), CccdPhotoSide.BACK),
                specs,
                zones.stream().map(z -> new ZoneSummary(z.getId(), z.getCode(), z.getName())).toList(),
                p.getCreatedAt(), p.getUpdatedAt()
        );
    }
}
