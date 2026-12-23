package com.homesos247.user.consent.repository;

import com.homesos247.common.enums.ConsentType;
import com.homesos247.user.consent.entity.UserConsent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserConsentRepository extends JpaRepository<UserConsent, UUID> {

    List<UserConsent> findByUserIdOrderByAcceptedAtDesc(UUID userId);

    List<UserConsent> findByUserIdAndRevokedAtIsNullOrderByAcceptedAtDesc(UUID userId);

    List<UserConsent> findByUserIdAndConsentTypeAndRevokedAtIsNull(UUID userId, ConsentType consentType);

    Optional<UserConsent> findFirstByUserIdAndConsentTypeAndRevokedAtIsNullOrderByAcceptedAtDesc(
            UUID userId, ConsentType consentType);

    boolean existsByUserIdAndConsentTypeAndRevokedAtIsNull(UUID userId, ConsentType consentType);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update UserConsent c set c.revokedAt = :now where c.user.id = :userId and c.revokedAt is null")
    int revokeAllActiveByUserId(@Param("userId") UUID userId, @Param("now") Instant now);
}
