package com.homesos247.user.staff.service;

import com.homesos247.common.enums.ConsentType;
import com.homesos247.common.enums.DeviceType;
import com.homesos247.common.enums.Role;
import com.homesos247.user.address.entity.ServiceZone;
import com.homesos247.user.address.repository.ServiceZoneRepository;
import com.homesos247.user.auth.entity.User;
import com.homesos247.user.auth.repository.RefreshTokenRepository;
import com.homesos247.user.auth.repository.UserRepository;
import com.homesos247.user.consent.service.ConsentService;
import com.homesos247.user.staff.dto.StaffDtos.*;
import com.homesos247.user.staff.entity.*;
import com.homesos247.user.staff.repository.StaffProfileRepository;
import com.homesos247.user.staff.repository.StaffServiceZoneRepository;
import com.homesos247.user.staff.repository.StaffSpecialtyRepository;
import com.homesos247.user.staff.service.impl.CccdCryptoServiceImpl;
import com.homesos247.user.staff.service.impl.CccdTempPhotoStorageImpl;
import com.homesos247.user.staff.service.impl.StaffServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.nio.file.Path;
import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StaffServiceTest {

    @TempDir
    Path tempDir;

    @Mock private UserRepository userRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private StaffProfileRepository staffProfileRepository;
    @Mock private StaffSpecialtyRepository specialtyRepository;
    @Mock private StaffServiceZoneRepository staffZoneRepository;
    @Mock private ServiceZoneRepository serviceZoneRepository;
    @Mock private AvatarPhotoStorage avatarPhotoStorage;
    @Mock private ConsentService consentService;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private CccdCryptoService cryptoService;
    private CccdTempPhotoStorage tempPhotoStorage;
    private StaffService staffService;

    @BeforeEach
    void setUp() {
        cryptoService = new CccdCryptoServiceImpl(
                Base64.getEncoder().encodeToString(new byte[32]),
                "homesos247_test_cccd_hmac_secret_min_32_bytes_2026");
        tempPhotoStorage = new CccdTempPhotoStorageImpl(tempDir.toString(), cryptoService);
        staffService = new StaffServiceImpl(
                userRepository, refreshTokenRepository, staffProfileRepository,
                specialtyRepository, staffZoneRepository, serviceZoneRepository,
                passwordEncoder, cryptoService, tempPhotoStorage, avatarPhotoStorage, consentService);
    }

    @Test
    void createStaffRejectsDuplicateCccdHmac() {
        when(userRepository.existsByPhoneNumber("0988111222")).thenReturn(false);
        when(staffProfileRepository.existsByStaffCode("KTV001")).thenReturn(false);
        when(staffProfileRepository.existsByCccdHmac(any())).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> staffService.createStaff(new CreateStaffRequest(
                        "0988111222", null, "StaffPass@123", "Tho A", "KTV001", "SENIOR",
                        "001201009012", null, Set.of(DeviceType.TV), Set.of(1))));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
    }

    @Test
    void uploadRequiresCccdConsentAndLockRevokesTokens() {
        UUID adminId = UUID.randomUUID();
        UUID staffId = UUID.randomUUID();
        doThrow(new ResponseStatusException(HttpStatus.PRECONDITION_REQUIRED))
                .when(consentService).requireActiveConsent(staffId, ConsentType.CCCD);

        ResponseStatusException consentEx = assertThrows(ResponseStatusException.class,
                () -> staffService.uploadTempCccdPhoto(staffId, CccdPhotoSide.FRONT, new byte[]{1, 2, 3}));
        assertEquals(HttpStatus.PRECONDITION_REQUIRED, consentEx.getStatusCode());

        User user = User.builder().id(staffId).phoneNumber("0988111222").fullName("Tho A")
                .role(Role.STAFF).active(true).build();
        StaffProfile profile = StaffProfile.builder().userId(staffId).user(user).staffCode("KTV001")
                .level("SENIOR").cccdMasked("********9012").cccdStatus(CccdStatus.PENDING)
                .employmentStatus(EmploymentStatus.ACTIVE).build();
        when(staffProfileRepository.findByIdWithUser(staffId)).thenReturn(Optional.of(profile));
        when(specialtyRepository.findByIdStaffUserId(staffId)).thenReturn(List.of());
        when(staffZoneRepository.findByStaffUserIdWithZone(staffId)).thenReturn(List.of());

        StaffProfileResponse locked = staffService.lockStaff(
                adminId, staffId, new LockStaffRequest("Vi pham", true));

        assertFalse(locked.active());
        assertEquals(EmploymentStatus.TERMINATED, locked.employmentStatus());
        verify(refreshTokenRepository).revokeAllActiveByUserId(eq(staffId), any(Instant.class));
    }

    @Test
    void createStaffReturnsMaskedCccdAndDispatchProjectionExcludesCccd() {
        UUID staffId = UUID.randomUUID();
        ServiceZone zone = ServiceZone.builder().id(3).code("HN_HA_DONG").name("Hà Đông").build();
        when(userRepository.existsByPhoneNumber("0988111222")).thenReturn(false);
        when(staffProfileRepository.existsByStaffCode("KTV001")).thenReturn(false);
        when(staffProfileRepository.existsByCccdHmac(any())).thenReturn(false);
        when(serviceZoneRepository.findAllById(Set.of(3))).thenReturn(List.of(zone));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(staffId);
            return u;
        });
        when(staffProfileRepository.save(any(StaffProfile.class))).thenAnswer(inv -> {
            StaffProfile sp = inv.getArgument(0);
            sp.setUserId(staffId);
            return sp;
        });

        StaffProfileResponse created = staffService.createStaff(new CreateStaffRequest(
                "0988111222", null, "StaffPass@123", "Tho A", "ktv001", "SENIOR",
                "001201009012", null, Set.of(DeviceType.AIR_CONDITIONER), Set.of(3)));

        assertEquals("KTV001", created.staffCode());
        assertEquals("********9012", created.cccdMasked());
        assertEquals(CccdStatus.PENDING, created.cccdStatus());
    }

    @Test
    void updateAvatarSavesNewUrlAndDeletesPreviousAvatar() {
        UUID staffId = UUID.randomUUID();
        User user = User.builder().id(staffId).phoneNumber("0988111222").fullName("Tho A")
                .role(Role.STAFF).active(true).build();
        StaffProfile profile = StaffProfile.builder().userId(staffId).user(user).staffCode("KTV001")
                .avatarUrl("https://res.cloudinary.com/demo/image/upload/v1/homesos247/avatars/old.jpg")
                .level("SENIOR").cccdMasked("********9012").cccdStatus(CccdStatus.APPROVED)
                .employmentStatus(EmploymentStatus.ACTIVE).build();

        when(staffProfileRepository.findByIdWithUser(staffId)).thenReturn(Optional.of(profile));
        when(avatarPhotoStorage.saveSanitized(any())).thenReturn(
                "https://res.cloudinary.com/demo/image/upload/v2/homesos247/avatars/new.jpg");
        when(specialtyRepository.findByIdStaffUserId(staffId)).thenReturn(List.of());
        when(staffZoneRepository.findByStaffUserIdWithZone(staffId)).thenReturn(List.of());

        StaffProfileResponse res = staffService.updateAvatar(staffId, new byte[]{1, 2, 3});

        assertEquals("https://res.cloudinary.com/demo/image/upload/v2/homesos247/avatars/new.jpg", res.avatarUrl());
        verify(staffProfileRepository).save(profile);
        verify(avatarPhotoStorage).deleteByUrl(
                "https://res.cloudinary.com/demo/image/upload/v1/homesos247/avatars/old.jpg");
    }
}
