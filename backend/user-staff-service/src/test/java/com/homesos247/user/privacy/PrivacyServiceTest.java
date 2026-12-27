package com.homesos247.user.privacy;

import com.homesos247.common.enums.Role;
import com.homesos247.user.address.repository.CustomerAddressRepository;
import com.homesos247.user.address.repository.ServiceZoneRepository;
import com.homesos247.user.audit.service.AuditLogService;
import com.homesos247.user.auth.entity.User;
import com.homesos247.user.auth.repository.DeviceSessionRepository;
import com.homesos247.user.auth.repository.EmailVerificationRepository;
import com.homesos247.user.auth.repository.RefreshTokenRepository;
import com.homesos247.user.auth.repository.UserRepository;
import com.homesos247.user.auth.service.EmailVerificationService;
import com.homesos247.user.consent.repository.UserConsentRepository;
import com.homesos247.user.consent.service.ConsentService;
import com.homesos247.user.privacy.dto.PrivacyDtos.*;
import com.homesos247.user.privacy.service.PrivacyService;
import com.homesos247.user.privacy.service.impl.PrivacyServiceImpl;
import com.homesos247.user.shift.repository.ShiftCheckinRepository;
import com.homesos247.user.shift.repository.WorkShiftRepository;
import com.homesos247.user.shift.service.SelfiePhotoStorage;
import com.homesos247.user.staff.dto.StaffDtos.RevealCccdRequest;
import com.homesos247.user.staff.entity.CccdStatus;
import com.homesos247.user.staff.entity.EmploymentStatus;
import com.homesos247.user.staff.entity.StaffProfile;
import com.homesos247.user.staff.repository.StaffProfileRepository;
import com.homesos247.user.staff.repository.StaffServiceZoneRepository;
import com.homesos247.user.staff.repository.StaffSpecialtyRepository;
import com.homesos247.user.staff.service.AvatarPhotoStorage;
import com.homesos247.user.staff.service.CccdCryptoService;
import com.homesos247.user.staff.service.CccdTempPhotoStorage;
import com.homesos247.user.staff.service.StaffService;
import com.homesos247.user.staff.service.impl.StaffServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PrivacyServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private DeviceSessionRepository deviceSessionRepository;
    @Mock private EmailVerificationRepository emailVerificationRepository;
    @Mock private UserConsentRepository userConsentRepository;
    @Mock private CustomerAddressRepository customerAddressRepository;
    @Mock private StaffProfileRepository staffProfileRepository;
    @Mock private WorkShiftRepository workShiftRepository;
    @Mock private ShiftCheckinRepository shiftCheckinRepository;
    @Mock private CccdTempPhotoStorage cccdTempPhotoStorage;
    @Mock private AvatarPhotoStorage avatarPhotoStorage;
    @Mock private SelfiePhotoStorage selfiePhotoStorage;
    @Mock private AuditLogService auditLogService;

    @Mock private StaffSpecialtyRepository staffSpecialtyRepository;
    @Mock private StaffServiceZoneRepository staffServiceZoneRepository;
    @Mock private ServiceZoneRepository serviceZoneRepository;
    @Mock private CccdCryptoService cccdCryptoService;
    @Mock private ConsentService consentService;
    @Mock private EmailVerificationService emailVerificationService;

    private PasswordEncoder passwordEncoder;
    private PrivacyService privacyService;
    private StaffService staffService;

    @BeforeEach
    void setup() {
        passwordEncoder = new BCryptPasswordEncoder(4);
        privacyService = new PrivacyServiceImpl(
                userRepository,
                refreshTokenRepository,
                deviceSessionRepository,
                emailVerificationRepository,
                userConsentRepository,
                customerAddressRepository,
                staffProfileRepository,
                workShiftRepository,
                shiftCheckinRepository,
                cccdTempPhotoStorage,
                avatarPhotoStorage,
                selfiePhotoStorage,
                passwordEncoder,
                auditLogService
        );
        staffService = new StaffServiceImpl(
                userRepository,
                refreshTokenRepository,
                deviceSessionRepository,
                staffProfileRepository,
                staffSpecialtyRepository,
                staffServiceZoneRepository,
                serviceZoneRepository,
                passwordEncoder,
                cccdCryptoService,
                cccdTempPhotoStorage,
                avatarPhotoStorage,
                consentService,
                auditLogService,
                emailVerificationService
        );
    }

    @Test
    void deleteMyCustomerAccount_validPassword_anonymizesCustomerAndReleasesPhone() {
        UUID customerId = UUID.randomUUID();
        User customer = User.builder()
                .id(customerId)
                .phoneNumber("0912345678")
                .email("khach@example.com")
                .fullName("Nguyễn Thị Khách")
                .passwordHash(passwordEncoder.encode("SecretPass@123"))
                .role(Role.CUSTOMER)
                .active(true)
                .mustChangePassword(false)
                .build();

        when(userRepository.findById(customerId)).thenReturn(Optional.of(customer));
        when(refreshTokenRepository.revokeAllActiveByUserId(eq(customerId), any(), any())).thenReturn(2);
        when(userConsentRepository.revokeAllActiveByUserId(eq(customerId), any())).thenReturn(1);
        when(customerAddressRepository.deleteAllByUserId(customerId)).thenReturn(3);
        when(staffProfileRepository.findById(customerId)).thenReturn(Optional.empty());
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AnonymizeResultResponse res = privacyService.deleteMyCustomerAccount(
                customerId, new DeleteMyAccountRequest("SecretPass@123", "Không còn nhu cầu sử dụng"));

        assertThat(res.userId()).isEqualTo(customerId);
        assertThat(res.revokedRefreshTokens()).isEqualTo(2);
        assertThat(res.revokedConsents()).isEqualTo(1);
        assertThat(res.deletedAddresses()).isEqualTo(3);
        assertThat(res.cancelledFutureShifts()).isZero();

        assertThat(customer.getPhoneNumber()).startsWith("DEL_").hasSize(20);
        assertThat(customer.getEmail()).isNull();
        assertThat(customer.isEmailVerified()).isFalse();
        assertThat(customer.getPasswordHash()).isEqualTo(PrivacyServiceImpl.DELETED_PASSWORD_SENTINEL);
        assertThat(customer.isActive()).isFalse();

        verify(emailVerificationRepository).deleteAllByUserId(customerId);
        verifyNoInteractions(workShiftRepository, cccdTempPhotoStorage, avatarPhotoStorage);
        verify(userRepository).save(customer);
    }

    @Test
    void deleteMyCustomerAccount_wrongPassword_throws400WithoutMutations() {
        UUID customerId = UUID.randomUUID();
        User customer = User.builder()
                .id(customerId)
                .phoneNumber("0912345678")
                .fullName("Nguyễn Thị Khách")
                .passwordHash(passwordEncoder.encode("CorrectPass@123"))
                .role(Role.CUSTOMER)
                .active(true)
                .build();
        when(userRepository.findById(customerId)).thenReturn(Optional.of(customer));

        ResponseStatusException ex = catchThrowableOfType(
                ResponseStatusException.class,
                () -> privacyService.deleteMyCustomerAccount(
                        customerId, new DeleteMyAccountRequest("WrongPass@123", "Lý do")));

        assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        verifyNoInteractions(refreshTokenRepository, userConsentRepository, customerAddressRepository);
        verify(userRepository, never()).save(any());
    }

    @Test
    void deleteMyCustomerAccount_nonCustomer_throws403() {
        UUID staffId = UUID.randomUUID();
        User staff = User.builder()
                .id(staffId)
                .phoneNumber("0988777666")
                .fullName("KTV B")
                .passwordHash(passwordEncoder.encode("StaffPass@123"))
                .role(Role.STAFF)
                .active(true)
                .build();
        when(userRepository.findById(staffId)).thenReturn(Optional.of(staff));

        ResponseStatusException ex = catchThrowableOfType(
                ResponseStatusException.class,
                () -> privacyService.deleteMyCustomerAccount(
                        staffId, new DeleteMyAccountRequest("StaffPass@123", null)));

        assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void deleteMyCustomerAccount_alreadyDeleted_throws410() {
        UUID customerId = UUID.randomUUID();
        User deleted = User.builder()
                .id(customerId)
                .phoneNumber("DEL_1234567890abcdef")
                .fullName("Người dùng đã xóa")
                .passwordHash(PrivacyServiceImpl.DELETED_PASSWORD_SENTINEL)
                .role(Role.CUSTOMER)
                .active(false)
                .build();
        when(userRepository.findById(customerId)).thenReturn(Optional.of(deleted));

        ResponseStatusException ex = catchThrowableOfType(
                ResponseStatusException.class,
                () -> privacyService.deleteMyCustomerAccount(
                        customerId, new DeleteMyAccountRequest("AnyPass@123", null)));

        assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.GONE);
    }

    @Test
    void anonymizeUserByAdmin_staffWithPhotosAndShifts_cleansAllPiiAndTerminates() {
        UUID adminId = UUID.randomUUID();
        UUID staffId = UUID.randomUUID();
        User staffUser = User.builder()
                .id(staffId)
                .phoneNumber("0988111222")
                .email("ktv@homesos247.vn")
                .fullName("Trần Văn Thợ")
                .passwordHash(passwordEncoder.encode("StaffPass@123"))
                .role(Role.STAFF)
                .active(true)
                .mustChangePassword(true)
                .build();
        StaffProfile profile = StaffProfile.builder()
                .userId(staffId)
                .user(staffUser)
                .staffCode("STF-009")
                .avatarUrl("https://res.cloudinary.com/demo/image/upload/homesos247/avatars/abc.jpg")
                .level("SENIOR")
                .cccdEncrypted("cipherTextBase64")
                .cccdHmac("hmacHashValue")
                .cccdMasked("0012****2345")
                .cccdStatus(CccdStatus.APPROVED)
                .employmentStatus(EmploymentStatus.ACTIVE)
                .build();

        when(userRepository.findById(staffId)).thenReturn(Optional.of(staffUser));
        when(refreshTokenRepository.revokeAllActiveByUserId(eq(staffId), any(), any())).thenReturn(1);
        when(userConsentRepository.revokeAllActiveByUserId(eq(staffId), any())).thenReturn(2);
        when(customerAddressRepository.deleteAllByUserId(staffId)).thenReturn(0);
        when(staffProfileRepository.findById(staffId)).thenReturn(Optional.of(profile));
        when(workShiftRepository.cancelAllScheduledByStaffUserId(staffId)).thenReturn(4);
        when(staffProfileRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        AnonymizeResultResponse res = privacyService.anonymizeUserByAdmin(
                adminId, staffId, new AdminAnonymizeRequest("Nhân sự nghỉ việc và yêu cầu xóa dữ liệu"));

        assertThat(res.cancelledFutureShifts()).isEqualTo(4);
        assertThat(res.revokedRefreshTokens()).isEqualTo(1);
        assertThat(res.revokedConsents()).isEqualTo(2);

        verify(cccdTempPhotoStorage).deleteAllForStaff(staffId);
        verify(avatarPhotoStorage).deleteByUrl("https://res.cloudinary.com/demo/image/upload/homesos247/avatars/abc.jpg");
        verify(staffProfileRepository).save(profile);
        verify(userRepository).save(staffUser);

        assertThat(profile.getAvatarUrl()).isNull();
        assertThat(profile.getCccdEncrypted()).isEqualTo(PrivacyServiceImpl.ANONYMIZED_CCCD_SENTINEL);
        assertThat(profile.getCccdHmac()).isEqualTo("DEL_" + staffId);
        assertThat(profile.getCccdMasked()).isEqualTo("************");
        assertThat(profile.getEmploymentStatus()).isEqualTo(EmploymentStatus.TERMINATED);

        assertThat(staffUser.isActive()).isFalse();
        assertThat(staffUser.isMustChangePassword()).isFalse();
        assertThat(staffUser.getPhoneNumber()).startsWith("DEL_").hasSize(20);
        assertThat(staffUser.getPasswordHash()).isEqualTo(PrivacyServiceImpl.DELETED_PASSWORD_SENTINEL);
    }

    @Test
    void anonymizeUserByAdmin_selfOrOtherAdmin_rejected() {
        UUID adminId = UUID.randomUUID();
        UUID otherAdminId = UUID.randomUUID();
        User otherAdmin = User.builder()
                .id(otherAdminId)
                .phoneNumber("0900000001")
                .fullName("Admin 2")
                .passwordHash("hash")
                .role(Role.ADMIN)
                .active(true)
                .build();

        ResponseStatusException selfEx = catchThrowableOfType(
                ResponseStatusException.class,
                () -> privacyService.anonymizeUserByAdmin(adminId, adminId, new AdminAnonymizeRequest("Lý do")));
        assertThat(selfEx.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

        when(userRepository.findById(otherAdminId)).thenReturn(Optional.of(otherAdmin));
        ResponseStatusException adminEx = catchThrowableOfType(
                ResponseStatusException.class,
                () -> privacyService.anonymizeUserByAdmin(adminId, otherAdminId, new AdminAnonymizeRequest("Lý do")));
        assertThat(adminEx.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void revealCccd_afterAnonymization_throws410Gone() {
        UUID adminId = UUID.randomUUID();
        UUID staffId = UUID.randomUUID();
        StaffProfile anonymizedProfile = StaffProfile.builder()
                .userId(staffId)
                .staffCode("STF-009")
                .cccdEncrypted(PrivacyServiceImpl.ANONYMIZED_CCCD_SENTINEL)
                .cccdHmac("DEL_" + staffId)
                .cccdMasked("************")
                .employmentStatus(EmploymentStatus.TERMINATED)
                .build();
        when(staffProfileRepository.findByIdWithUser(staffId)).thenReturn(Optional.of(anonymizedProfile));

        ResponseStatusException ex = catchThrowableOfType(
                ResponseStatusException.class,
                () -> staffService.revealCccd(adminId, staffId, new RevealCccdRequest("Kiểm tra hồ sơ cũ")));

        assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.GONE);
        verifyNoInteractions(cccdCryptoService);
    }
}
