package com.homesos247.user.consent.service;

import com.homesos247.common.enums.ConsentType;
import com.homesos247.user.auth.entity.User;
import com.homesos247.user.auth.repository.UserRepository;
import com.homesos247.user.consent.dto.ConsentDtos.AcceptConsentRequest;
import com.homesos247.user.consent.dto.ConsentDtos.ConsentResponse;
import com.homesos247.user.consent.entity.UserConsent;
import com.homesos247.user.consent.repository.UserConsentRepository;
import com.homesos247.user.consent.service.impl.ConsentServiceImpl;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ConsentServiceTest {

    @Mock
    private UserConsentRepository consentRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private ConsentServiceImpl consentService;

    @Test
    void acceptIsIdempotentForSamePolicyVersion() {
        UUID userId = UUID.randomUUID();
        User user = User.builder().id(userId).build();
        UserConsent existing = UserConsent.builder()
                .id(UUID.randomUUID())
                .user(user)
                .consentType(ConsentType.SELFIE)
                .policyVersion("v2026.01")
                .acceptedAt(Instant.now().minusSeconds(60))
                .build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(consentRepository.findByUserIdAndConsentTypeAndRevokedAtIsNull(userId, ConsentType.SELFIE))
                .thenReturn(List.of(existing));

        ConsentResponse res = consentService.accept(userId, new AcceptConsentRequest(ConsentType.SELFIE, "v2026.01"));

        assertEquals(existing.getId(), res.id());
        assertTrue(res.active());
        verify(consentRepository, never()).save(any());
    }

    @Test
    void acceptNewPolicyVersionRevokesPreviousAndCreatesNew() {
        UUID userId = UUID.randomUUID();
        User user = User.builder().id(userId).build();
        UserConsent oldConsent = UserConsent.builder()
                .id(UUID.randomUUID())
                .user(user)
                .consentType(ConsentType.CCCD)
                .policyVersion("v2.3-2026")
                .acceptedAt(Instant.now().minusSeconds(3600))
                .build();

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(consentRepository.findByUserIdAndConsentTypeAndRevokedAtIsNull(userId, ConsentType.CCCD))
                .thenReturn(List.of(oldConsent));
        when(consentRepository.save(any(UserConsent.class))).thenAnswer(inv -> {
            UserConsent c = inv.getArgument(0);
            c.setId(UUID.randomUUID());
            return c;
        });

        ConsentResponse res = consentService.accept(userId, new AcceptConsentRequest(ConsentType.CCCD, "v2026.01"));

        assertNotNull(oldConsent.getRevokedAt());
        assertEquals("v2026.01", res.policyVersion());
        assertTrue(res.active());
        verify(consentRepository).saveAll(List.of(oldConsent));
    }

    @Test
    void acceptRejectsUnknownOrExpiredPolicyVersion() {
        UUID userId = UUID.randomUUID();

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> consentService.accept(userId, new AcceptConsentRequest(ConsentType.CCCD, "v9999.99")));

        assertEquals(HttpStatus.BAD_REQUEST, ex.getStatusCode());
        verifyNoInteractions(consentRepository, userRepository);
    }

    @Test
    void listMyConsents_includesRevokedHistory() {
        UUID userId = UUID.randomUUID();
        Instant now = Instant.now();
        UserConsent active = UserConsent.builder()
                .id(UUID.randomUUID())
                .consentType(ConsentType.SELFIE)
                .policyVersion("v2026.01")
                .acceptedAt(now.minusSeconds(10))
                .build();
        UserConsent revoked = UserConsent.builder()
                .id(UUID.randomUUID())
                .consentType(ConsentType.CCCD)
                .policyVersion("v2.3-2026")
                .acceptedAt(now.minusSeconds(100))
                .revokedAt(now.minusSeconds(50))
                .build();
        when(consentRepository.findByUserIdOrderByAcceptedAtDesc(userId))
                .thenReturn(List.of(active, revoked));

        List<ConsentResponse> res = consentService.listMyConsents(userId, false);

        assertEquals(2, res.size());
        assertTrue(res.get(0).active());
        assertFalse(res.get(1).active());
        assertEquals("v2.3-2026", res.get(1).policyVersion());
        assertNotNull(res.get(1).revokedAt());
        verify(consentRepository, never()).findByUserIdAndRevokedAtIsNullOrderByAcceptedAtDesc(any());
    }

    @Test
    void listMyConsents_activeOnlyUsesActiveQuery() {
        UUID userId = UUID.randomUUID();
        when(consentRepository.findByUserIdAndRevokedAtIsNullOrderByAcceptedAtDesc(userId))
                .thenReturn(List.of());

        assertTrue(consentService.listMyConsents(userId, true).isEmpty());
        verify(consentRepository).findByUserIdAndRevokedAtIsNullOrderByAcceptedAtDesc(userId);
    }

    @Test
    void revoke_marksActiveRecordsRevokedAndReturnsCount() {
        UUID userId = UUID.randomUUID();
        UserConsent active = UserConsent.builder()
                .id(UUID.randomUUID())
                .consentType(ConsentType.SELFIE)
                .policyVersion("v2026.01")
                .acceptedAt(Instant.now().minusSeconds(60))
                .build();
        when(consentRepository.findByUserIdAndConsentTypeAndRevokedAtIsNull(userId, ConsentType.SELFIE))
                .thenReturn(List.of(active));

        int count = consentService.revoke(userId, ConsentType.SELFIE);

        assertEquals(1, count);
        assertNotNull(active.getRevokedAt());
        verify(consentRepository).saveAll(List.of(active));
    }

    @Test
    void revoke_whenNoActiveConsent_returnsZeroWithoutSaving() {
        UUID userId = UUID.randomUUID();
        when(consentRepository.findByUserIdAndConsentTypeAndRevokedAtIsNull(userId, ConsentType.SELFIE))
                .thenReturn(List.of());

        assertEquals(0, consentService.revoke(userId, ConsentType.SELFIE));
        verify(consentRepository, never()).saveAll(any());
    }

    @Test
    void requireActiveConsentThrows428WhenMissing() {
        UUID userId = UUID.randomUUID();
        when(consentRepository.existsByUserIdAndConsentTypeAndRevokedAtIsNull(userId, ConsentType.SELFIE))
                .thenReturn(false);

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> consentService.requireActiveConsent(userId, ConsentType.SELFIE));

        assertEquals(HttpStatus.PRECONDITION_REQUIRED, ex.getStatusCode());
    }
}
