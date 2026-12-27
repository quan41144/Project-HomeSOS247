package com.homesos247.user.staff.service;

import com.homesos247.common.enums.ConsentType;
import com.homesos247.common.enums.DeviceType;
import com.homesos247.common.enums.Role;
import com.homesos247.user.address.entity.ServiceZone;
import com.homesos247.user.address.repository.ServiceZoneRepository;
import com.homesos247.user.audit.service.AuditLogService;
import com.homesos247.user.auth.entity.User;
import com.homesos247.user.auth.repository.DeviceSessionRepository;
import com.homesos247.user.auth.repository.RefreshTokenRepository;
import com.homesos247.user.auth.repository.UserRepository;
import com.homesos247.user.auth.service.EmailVerificationService;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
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
    @Mock private DeviceSessionRepository deviceSessionRepository;
    @Mock private AuditLogService auditLogService;
    @Mock private StaffProfileRepository staffProfileRepository;
    @Mock private StaffSpecialtyRepository specialtyRepository;
    @Mock private StaffServiceZoneRepository staffZoneRepository;
    @Mock private ServiceZoneRepository serviceZoneRepository;
    @Mock private AvatarPhotoStorage avatarPhotoStorage;
    @Mock private ConsentService consentService;
    @Mock private EmailVerificationService emailVerificationService;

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
                userRepository, refreshTokenRepository, deviceSessionRepository, staffProfileRepository,
                specialtyRepository, staffZoneRepository, serviceZoneRepository,
                passwordEncoder, cryptoService, tempPhotoStorage, avatarPhotoStorage, consentService,
                auditLogService, emailVerificationService);
    }

    @Test
    void createStaffCreatesAccountWithDefaultPasswordAndNoPii() {
        UUID staffId = UUID.randomUUID();
        when(userRepository.existsByPhoneNumber("0988111222")).thenReturn(false);
        when(staffProfileRepository.existsByStaffCode(any())).thenReturn(false);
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

        CreateStaffResponse res = staffService.createStaff(new CreateStaffRequest("0988111222"));

        assertEquals(staffId, res.userId());
        assertEquals("0988111222", res.phoneNumber());
        assertTrue(res.staffCode().startsWith("KTV-"));
        assertNotNull(res.initialPassword());
        assertEquals(12, res.initialPassword().length());
        assertNotEquals("123456", res.initialPassword());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        User savedUser = userCaptor.getValue();
        assertNull(savedUser.getFullName(), "Admin không được nhập hộ họ tên");
        assertEquals(Role.STAFF, savedUser.getRole());
        assertTrue(savedUser.isMustChangePassword());
        assertTrue(passwordEncoder.matches(res.initialPassword(), savedUser.getPasswordHash()));

        ArgumentCaptor<StaffProfile> profileCaptor = ArgumentCaptor.forClass(StaffProfile.class);
        verify(staffProfileRepository).save(profileCaptor.capture());
        StaffProfile savedProfile = profileCaptor.getValue();
        assertNull(savedProfile.getCccdEncrypted());
        assertNull(savedProfile.getCccdHmac());
        assertNull(savedProfile.getCccdMasked());
        assertEquals(CccdStatus.PENDING, savedProfile.getCccdStatus());
        verify(specialtyRepository, never()).saveAll(any());
        verify(staffZoneRepository, never()).saveAll(any());
    }

    @Test
    void createStaffRejectsDuplicatePhone() {
        when(userRepository.existsByPhoneNumber("0988111222")).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> staffService.createStaff(new CreateStaffRequest("0988111222")));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    void submitCccdRequiresConsent() {
        UUID staffId = UUID.randomUUID();
        doThrow(new ResponseStatusException(HttpStatus.PRECONDITION_REQUIRED))
                .when(consentService).requireActiveConsent(staffId, ConsentType.CCCD);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> staffService.submitMyCccd(staffId, new SubmitCccdRequest("001201009012")));

        assertEquals(HttpStatus.PRECONDITION_REQUIRED, ex.getStatusCode());
        verify(staffProfileRepository, never()).save(any());
    }

    @Test
    void submitCccdEncryptsMasksAndStoresHmac() {
        UUID staffId = UUID.randomUUID();
        User user = User.builder().id(staffId).phoneNumber("0988111222").fullName("Tho A")
                .role(Role.STAFF).active(true).build();
        StaffProfile profile = StaffProfile.builder().userId(staffId).user(user).staffCode("KTV001")
                .level("LEVEL_1").cccdStatus(CccdStatus.PENDING)
                .employmentStatus(EmploymentStatus.ACTIVE).build();

        when(staffProfileRepository.findByIdWithUser(staffId)).thenReturn(Optional.of(profile));
        when(staffProfileRepository.existsByCccdHmac(any())).thenReturn(false);
        when(staffProfileRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        StaffProfileResponse res = staffService.submitMyCccd(
                staffId, new SubmitCccdRequest("001201009012"));

        assertEquals("********9012", res.cccdMasked());
        assertEquals(CccdStatus.PENDING, res.cccdStatus());
        assertNotNull(profile.getCccdEncrypted());
        assertNotEquals("001201009012", profile.getCccdEncrypted());
        assertEquals("001201009012", cryptoService.decryptText(profile.getCccdEncrypted()));
        assertEquals(cryptoService.computeHmac("001201009012"), profile.getCccdHmac());
        verify(consentService).requireActiveConsent(staffId, ConsentType.CCCD);
    }

    @Test
    void submitCccdRejectsDuplicateCccdOfAnotherStaff() {
        UUID staffId = UUID.randomUUID();
        User user = User.builder().id(staffId).phoneNumber("0988111222")
                .role(Role.STAFF).active(true).build();
        StaffProfile profile = StaffProfile.builder().userId(staffId).user(user).staffCode("KTV001")
                .level("LEVEL_1").cccdStatus(CccdStatus.PENDING)
                .employmentStatus(EmploymentStatus.ACTIVE).build();

        when(staffProfileRepository.findByIdWithUser(staffId)).thenReturn(Optional.of(profile));
        when(staffProfileRepository.existsByCccdHmac(any())).thenReturn(true);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> staffService.submitMyCccd(staffId, new SubmitCccdRequest("001201009012")));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(staffProfileRepository, never()).save(any());
    }

    @Test
    void updateMyProfileUpdatesPiiAndMappings() {
        UUID staffId = UUID.randomUUID();
        ServiceZone zone = ServiceZone.builder().id(3).code("HN_HA_DONG").name("Hà Đông").build();
        User user = User.builder().id(staffId).phoneNumber("0988111222").fullName(null)
                .role(Role.STAFF).active(true).build();
        StaffProfile profile = StaffProfile.builder().userId(staffId).user(user).staffCode("KTV001")
                .level("LEVEL_1").cccdStatus(CccdStatus.PENDING)
                .employmentStatus(EmploymentStatus.ACTIVE).build();

        when(staffProfileRepository.findByIdWithUser(staffId)).thenReturn(Optional.of(profile));
        when(userRepository.existsByEmail("tho@example.com")).thenReturn(false);
        when(serviceZoneRepository.findAllById(Set.of(3))).thenReturn(List.of(zone));
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(staffProfileRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        StaffProfileResponse res = staffService.updateMyProfile(staffId, new StaffSelfProfileRequest(
                "Nguyễn Văn A", "tho@example.com", "LEVEL_2",
                Set.of(DeviceType.AIR_CONDITIONER), Set.of(3)));

        assertEquals("Nguyễn Văn A", res.fullName());
        assertEquals("tho@example.com", res.email());
        assertEquals("LEVEL_2", res.level());
        assertEquals(List.of(DeviceType.AIR_CONDITIONER), res.specialties());
        verify(specialtyRepository).saveAll(any());
        verify(staffZoneRepository).saveAll(any());
        verify(emailVerificationService).issueVerificationCode(user, "tho@example.com");
        assertFalse(res.emailVerified());
        assertFalse(res.profileCompleted(), "Chưa nộp CCCD/chưa xác minh email thì hồ sơ chưa hoàn thiện");
    }

    @Test
    void updateMyProfileChangingEmailResetsVerificationAndSendsNewCode() {
        UUID staffId = UUID.randomUUID();
        ServiceZone zone = ServiceZone.builder().id(3).code("HN_HA_DONG").name("Hà Đông").build();
        User user = User.builder().id(staffId).phoneNumber("0988111222").fullName("Tho A")
                .email("old@example.com").emailVerified(true)
                .role(Role.STAFF).active(true).build();
        StaffProfile profile = StaffProfile.builder().userId(staffId).user(user).staffCode("KTV001")
                .level("LEVEL_1").cccdStatus(CccdStatus.PENDING)
                .employmentStatus(EmploymentStatus.ACTIVE).build();

        when(staffProfileRepository.findByIdWithUser(staffId)).thenReturn(Optional.of(profile));
        when(userRepository.existsByEmail("new@example.com")).thenReturn(false);
        when(serviceZoneRepository.findAllById(Set.of(3))).thenReturn(List.of(zone));
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(staffProfileRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        StaffProfileResponse res = staffService.updateMyProfile(staffId, new StaffSelfProfileRequest(
                "Tho A", "NEW@example.com", "LEVEL_1",
                Set.of(DeviceType.TV), Set.of(3)));

        assertEquals("new@example.com", res.email());
        assertFalse(res.emailVerified());
        assertFalse(user.isEmailVerified());
        assertNull(user.getEmailVerifiedAt());
        verify(emailVerificationService).issueVerificationCode(user, "new@example.com");
    }

    @Test
    void updateMyProfileSameVerifiedEmailDoesNotResendCodeOrResetVerification() {
        UUID staffId = UUID.randomUUID();
        ServiceZone zone = ServiceZone.builder().id(3).code("HN_HA_DONG").name("Hà Đông").build();
        User user = User.builder().id(staffId).phoneNumber("0988111222").fullName("Tho A")
                .email("tho@example.com").emailVerified(true)
                .role(Role.STAFF).active(true).build();
        StaffProfile profile = StaffProfile.builder().userId(staffId).user(user).staffCode("KTV001")
                .level("LEVEL_1").cccdEncrypted("ENC")
                .cccdStatus(CccdStatus.PENDING)
                .employmentStatus(EmploymentStatus.ACTIVE).build();

        when(staffProfileRepository.findByIdWithUser(staffId)).thenReturn(Optional.of(profile));
        when(serviceZoneRepository.findAllById(Set.of(3))).thenReturn(List.of(zone));
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(staffProfileRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        StaffProfileResponse res = staffService.updateMyProfile(staffId, new StaffSelfProfileRequest(
                "Tho A", "tho@example.com", "LEVEL_1",
                Set.of(DeviceType.TV), Set.of(3)));

        assertTrue(res.emailVerified());
        assertTrue(res.profileCompleted());
        verify(emailVerificationService, never()).issueVerificationCode(any(), any());
    }

    @Test
    void updateMyProfileRejectsSelfSelectLevel3() {
        UUID staffId = UUID.randomUUID();
        User user = User.builder().id(staffId).phoneNumber("0988111222").fullName("Tho A")
                .role(Role.STAFF).active(true).build();
        StaffProfile profile = StaffProfile.builder().userId(staffId).user(user).staffCode("KTV001")
                .level("LEVEL_1").cccdStatus(CccdStatus.PENDING)
                .employmentStatus(EmploymentStatus.ACTIVE).build();
        when(staffProfileRepository.findByIdWithUser(staffId)).thenReturn(Optional.of(profile));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> staffService.updateMyProfile(staffId, new StaffSelfProfileRequest(
                        "Nguyễn Văn A", null, "LEVEL_3", Set.of(DeviceType.TV), Set.of(1))));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verify(staffProfileRepository, never()).save(any());
        verifyNoInteractions(userRepository, specialtyRepository, staffZoneRepository, serviceZoneRepository);
    }

    @Test
    void reviewCccdRequiresNoteWhenRejected() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> staffService.reviewCccd(UUID.randomUUID(), UUID.randomUUID(),
                        new ReviewCccdRequest(CccdStatus.REJECTED, "  ")));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verifyNoInteractions(staffProfileRepository, auditLogService);
    }

    @Test
    void reviewCccdApprovedRequiresBothPhotosThenDeletesAndAudits() throws Exception {
        UUID adminId = UUID.randomUUID();
        UUID staffId = UUID.randomUUID();
        User user = User.builder().id(staffId).phoneNumber("0988111222").fullName("Tho A")
                .role(Role.STAFF).active(true).build();
        StaffProfile profile = StaffProfile.builder().userId(staffId).user(user).staffCode("KTV001")
                .level("LEVEL_1").cccdEncrypted("encrypted").cccdMasked("********9012")
                .cccdStatus(CccdStatus.PENDING)
                .employmentStatus(EmploymentStatus.ACTIVE).build();
        when(staffProfileRepository.findByIdWithUser(staffId)).thenReturn(Optional.of(profile));

        BufferedImage img = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> staffService.reviewCccd(adminId, staffId,
                        new ReviewCccdRequest(CccdStatus.APPROVED, "OK")));
        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verifyNoInteractions(auditLogService);
        verify(staffProfileRepository, never()).save(any());

        tempPhotoStorage.saveEncrypted(staffId, CccdPhotoSide.FRONT, out.toByteArray());
        tempPhotoStorage.saveEncrypted(staffId, CccdPhotoSide.BACK, out.toByteArray());

        StaffProfileResponse res = staffService.reviewCccd(adminId, staffId,
                new ReviewCccdRequest(CccdStatus.APPROVED, "Đủ hồ sơ"));

        assertEquals(CccdStatus.APPROVED, res.cccdStatus());
        assertFalse(tempPhotoStorage.exists(staffId, CccdPhotoSide.FRONT));
        assertFalse(tempPhotoStorage.exists(staffId, CccdPhotoSide.BACK));
        verify(staffProfileRepository).save(profile);
        verify(auditLogService).record(eq(adminId), eq("ADMIN"), eq("REVIEW_CCCD"),
                eq("STAFF"), eq(staffId.toString()), any());
    }

    @Test
    void updateStaffByAdminOnlyChangesOperationalFields() {
        UUID staffId = UUID.randomUUID();
        ServiceZone zone = ServiceZone.builder().id(3).code("HN_HA_DONG").name("Hà Đông").build();
        User user = User.builder().id(staffId).phoneNumber("0988111222").fullName("Tho A")
                .role(Role.STAFF).active(true).build();
        StaffProfile profile = StaffProfile.builder().userId(staffId).user(user).staffCode("KTV001")
                .level("LEVEL_1").cccdStatus(CccdStatus.PENDING)
                .employmentStatus(EmploymentStatus.ACTIVE).build();

        when(staffProfileRepository.findByIdWithUser(staffId)).thenReturn(Optional.of(profile));
        when(serviceZoneRepository.findAllById(Set.of(3))).thenReturn(List.of(zone));
        when(staffProfileRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        StaffProfileResponse res = staffService.updateStaff(staffId, new UpdateStaffRequest(
                "LEVEL_3", Set.of(DeviceType.TV), Set.of(3)));

        assertEquals("LEVEL_3", res.level());
        assertEquals("Tho A", res.fullName(), "Admin không sửa PII");
        assertEquals("0988111222", user.getPhoneNumber());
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
        verify(refreshTokenRepository).revokeAllActiveByUserId(
                eq(staffId), any(Instant.class), any());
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

    @Test
    void dispatchProjectionExcludesCccd() {
        UUID staffId = UUID.randomUUID();
        User user = User.builder().id(staffId).phoneNumber("0988111222").fullName("Tho A")
                .role(Role.STAFF).active(true).build();
        StaffProfile profile = StaffProfile.builder().userId(staffId).user(user).staffCode("KTV001")
                .level("SENIOR").cccdEncrypted("ENCRYPTED").cccdHmac("HMAC")
                .cccdMasked("********9012").cccdStatus(CccdStatus.APPROVED)
                .employmentStatus(EmploymentStatus.ACTIVE).build();
        when(staffProfileRepository.findByIdWithUser(staffId)).thenReturn(Optional.of(profile));
        when(specialtyRepository.findByIdStaffUserId(staffId)).thenReturn(List.of(
                StaffSpecialty.builder().id(new StaffSpecialtyId(staffId, DeviceType.TV)).build()));
        when(staffZoneRepository.findByStaffUserIdWithZone(staffId)).thenReturn(List.of(
                StaffServiceZone.builder().id(new StaffServiceZoneId(staffId, 1))
                        .zone(ServiceZone.builder().id(1).code("HN").name("HN").build()).build()));

        StaffDispatchProjection projection = staffService.getDispatchProjection(staffId);

        assertTrue(projection.cccdApproved());
        assertEquals(List.of(DeviceType.TV), projection.specialties());
        assertEquals(List.of(1), projection.zoneIds());
    }

    @Test
    void updateMyProfileRejectsLockedStaff() {
        UUID staffId = UUID.randomUUID();
        User lockedUser = User.builder().id(staffId).phoneNumber("0988111222").fullName("Tho A")
                .role(Role.STAFF).active(false).build();
        StaffProfile profile = StaffProfile.builder().userId(staffId).user(lockedUser).staffCode("KTV001")
                .level("LEVEL_1").cccdStatus(CccdStatus.PENDING)
                .employmentStatus(EmploymentStatus.INACTIVE).build();
        when(staffProfileRepository.findByIdWithUser(staffId)).thenReturn(Optional.of(profile));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> staffService.updateMyProfile(staffId, new StaffSelfProfileRequest(
                        "Nguyễn Văn A", null, "LEVEL_1",
                        Set.of(DeviceType.TV), Set.of(1))));

        assertEquals(HttpStatus.FORBIDDEN, ex.getStatusCode());
        verify(userRepository, never()).save(any());
        verify(staffProfileRepository, never()).save(any());
    }

    @Test
    void reviewCccdRejectsWhenStaffHasNotSubmittedCccd() {
        UUID staffId = UUID.randomUUID();
        User user = User.builder().id(staffId).phoneNumber("0988111222").fullName(null)
                .role(Role.STAFF).active(true).build();
        StaffProfile profile = StaffProfile.builder().userId(staffId).user(user).staffCode("KTV001")
                .level("LEVEL_1").cccdStatus(CccdStatus.PENDING)
                .employmentStatus(EmploymentStatus.ACTIVE).build();
        when(staffProfileRepository.findByIdWithUser(staffId)).thenReturn(Optional.of(profile));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> staffService.reviewCccd(UUID.randomUUID(), staffId,
                        new ReviewCccdRequest(CccdStatus.APPROVED, "OK")));

        assertEquals(HttpStatus.CONFLICT, ex.getStatusCode());
        verify(staffProfileRepository, never()).save(any());
    }
}
