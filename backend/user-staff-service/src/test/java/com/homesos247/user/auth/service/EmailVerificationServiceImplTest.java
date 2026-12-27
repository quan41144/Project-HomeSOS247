package com.homesos247.user.auth.service;

import com.homesos247.common.enums.Role;
import com.homesos247.user.audit.service.AuditLogService;
import com.homesos247.user.auth.entity.EmailVerification;
import com.homesos247.user.auth.entity.User;
import com.homesos247.user.auth.repository.EmailVerificationRepository;
import com.homesos247.user.auth.repository.UserRepository;
import com.homesos247.user.auth.service.impl.EmailVerificationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EmailVerificationServiceImplTest {

    @Mock private EmailVerificationRepository verificationRepository;
    @Mock private UserRepository userRepository;
    @Mock private EmailVerificationSender sender;
    @Mock private AuditLogService auditLogService;

    private EmailVerificationServiceImpl service;
    private User user;

    private record Issued(String rawCode, EmailVerification entity) {}

    @BeforeEach
    void setUp() {
        service = new EmailVerificationServiceImpl(
                verificationRepository, userRepository, sender, auditLogService,
                "unit_test_jwt_secret_key_must_be_at_least_32_bytes_long",
                Duration.ofMinutes(10), 60, 5);
        user = User.builder()
                .id(UUID.randomUUID())
                .phoneNumber("0912345678")
                .email("user@example.com")
                .fullName("Nguyen Van A")
                .role(Role.CUSTOMER)
                .active(true)
                .emailVerified(false)
                .build();
    }

    private Issued issueAndCapture() {
        when(verificationRepository.findUnconsumedByUserIdForUpdate(user.getId())).thenReturn(List.of());
        when(verificationRepository.save(any(EmailVerification.class))).thenAnswer(inv -> inv.getArgument(0));

        service.issueVerificationCode(user, "USER@example.com");

        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(sender).sendVerificationCode(eq("user@example.com"), codeCaptor.capture(), eq(Duration.ofMinutes(10)));
        String rawCode = codeCaptor.getValue();
        assertTrue(rawCode.matches("^\\d{6}$"), "code must be 6 digits");
        ArgumentCaptor<EmailVerification> captor = ArgumentCaptor.forClass(EmailVerification.class);
        verify(verificationRepository).save(captor.capture());
        EmailVerification entity = captor.getValue();
        assertEquals("user@example.com", entity.getEmail());
        assertNotEquals(rawCode, entity.getCodeHash(), "code must be stored hashed");
        clearInvocations(verificationRepository, sender, userRepository, auditLogService);
        return new Issued(rawCode, entity);
    }

    @Test
    void issueVerificationCodeHashesCodeConsumesOldCodesAndSendsEmail() {
        EmailVerification old = EmailVerification.builder()
                .id(UUID.randomUUID()).user(user).email("user@example.com")
                .codeHash("old").expiresAt(Instant.now().plusSeconds(60))
                .build();
        when(verificationRepository.findUnconsumedByUserIdForUpdate(user.getId())).thenReturn(List.of(old));
        when(verificationRepository.save(any(EmailVerification.class))).thenAnswer(inv -> inv.getArgument(0));

        service.issueVerificationCode(user, "USER@example.com");

        assertNotNull(old.getConsumedAt(), "old pending codes must be invalidated");
        verify(verificationRepository).saveAll(List.of(old));
        verify(sender).sendVerificationCode(eq("user@example.com"), anyString(), eq(Duration.ofMinutes(10)));
    }

    @Test
    void verifyEmailWithCorrectCodeMarksVerifiedAndAudits() {
        Issued issued = issueAndCapture();
        when(userRepository.findByEmailForUpdate("user@example.com")).thenReturn(Optional.of(user));
        when(verificationRepository.findUnconsumedByUserIdForUpdate(user.getId()))
                .thenReturn(List.of(issued.entity()));
        when(verificationRepository.save(any(EmailVerification.class))).thenAnswer(inv -> inv.getArgument(0));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        User verified = service.verifyEmail("USER@example.com", issued.rawCode());

        assertTrue(verified.isEmailVerified());
        assertNotNull(verified.getEmailVerifiedAt());
        assertNotNull(issued.entity().getConsumedAt());
        verify(auditLogService).record(eq(user.getId()), eq("CUSTOMER"), eq("VERIFY_EMAIL"),
                eq("USER"), eq(user.getId().toString()), any());
    }

    @Test
    void verifyEmailWithWrongCodeIncrementsAttemptsAndThrows400() {
        Issued issued = issueAndCapture();
        issued.entity().setAttempts(0);
        when(userRepository.findByEmailForUpdate("user@example.com")).thenReturn(Optional.of(user));
        when(verificationRepository.findUnconsumedByUserIdForUpdate(user.getId()))
                .thenReturn(List.of(issued.entity()));
        when(verificationRepository.save(any(EmailVerification.class))).thenAnswer(inv -> inv.getArgument(0));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.verifyEmail("user@example.com", "000000"));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertEquals(1, issued.entity().getAttempts());
        verify(verificationRepository).save(issued.entity());
        verify(userRepository, never()).save(any());
        assertFalse(user.isEmailVerified());
    }

    @Test
    void verifyEmailAfterMaxWrongAttemptsThrows429() {
        Issued issued = issueAndCapture();
        issued.entity().setAttempts(5);
        when(userRepository.findByEmailForUpdate("user@example.com")).thenReturn(Optional.of(user));
        when(verificationRepository.findUnconsumedByUserIdForUpdate(user.getId()))
                .thenReturn(List.of(issued.entity()));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.verifyEmail("user@example.com", "000000"));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getStatusCode());
        verify(verificationRepository, never()).save(any());
    }

    @Test
    void verifyEmailWithExpiredCodeThrows400() {
        Issued issued = issueAndCapture();
        issued.entity().setExpiresAt(Instant.now().minusSeconds(1));
        when(userRepository.findByEmailForUpdate("user@example.com")).thenReturn(Optional.of(user));
        when(verificationRepository.findUnconsumedByUserIdForUpdate(user.getId()))
                .thenReturn(List.of(issued.entity()));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.verifyEmail("user@example.com", "123456"));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        assertTrue(ex.getReason() != null && ex.getReason().contains("hết hạn"));
    }

    @Test
    void verifyEmailUnknownEmailThrows400GenericMessage() {
        when(userRepository.findByEmailForUpdate("missing@example.com")).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.verifyEmail("missing@example.com", "123456"));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
    }

    @Test
    void verifyEmailAlreadyVerifiedIsIdempotent() {
        user.setEmailVerified(true);
        when(userRepository.findByEmailForUpdate("user@example.com")).thenReturn(Optional.of(user));

        User result = service.verifyEmail("user@example.com", "123456");

        assertSame(user, result);
        verify(verificationRepository, never()).findUnconsumedByUserIdForUpdate(any());
    }

    @Test
    void resendVerificationUnknownOrVerifiedEmailSilentlyDoesNothing() {
        when(userRepository.findByEmail("missing@example.com")).thenReturn(Optional.empty());
        service.resendVerificationCode("missing@example.com");

        user.setEmailVerified(true);
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        service.resendVerificationCode("user@example.com");

        verifyNoInteractions(verificationRepository, sender);
    }

    @Test
    void resendVerificationWithinCooldownThrows429() {
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(verificationRepository.findFirstByUserIdOrderByCreatedAtDesc(user.getId()))
                .thenReturn(Optional.of(EmailVerification.builder()
                        .id(UUID.randomUUID()).user(user).email("user@example.com")
                        .codeHash("x").expiresAt(Instant.now().plusSeconds(600))
                        .createdAt(Instant.now().minusSeconds(5))
                        .build()));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.resendVerificationCode("user@example.com"));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, ex.getStatusCode());
        verifyNoInteractions(sender);
    }

    @Test
    void issueVerificationCodeWhenSenderFailsThrows503() {
        when(verificationRepository.findUnconsumedByUserIdForUpdate(user.getId())).thenReturn(List.of());
        when(verificationRepository.save(any(EmailVerification.class))).thenAnswer(inv -> inv.getArgument(0));
        doThrow(new IllegalStateException("smtp down")).when(sender)
                .sendVerificationCode(anyString(), anyString(), any());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> service.issueVerificationCode(user, "user@example.com"));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatusCode());
    }
}
