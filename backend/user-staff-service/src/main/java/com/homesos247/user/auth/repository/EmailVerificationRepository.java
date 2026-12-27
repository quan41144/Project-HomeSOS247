package com.homesos247.user.auth.repository;

import com.homesos247.user.auth.entity.EmailVerification;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface EmailVerificationRepository extends JpaRepository<EmailVerification, UUID> {

    Optional<EmailVerification> findFirstByUserIdOrderByCreatedAtDesc(UUID userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select e from EmailVerification e where e.user.id = :userId and e.consumedAt is null order by e.createdAt desc")
    List<EmailVerification> findUnconsumedByUserIdForUpdate(@Param("userId") UUID userId);

    @Modifying
    @Query("delete from EmailVerification e where e.user.id = :userId")
    int deleteAllByUserId(@Param("userId") UUID userId);
}
