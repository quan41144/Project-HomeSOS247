package com.homesos247.user.auth.repository;

import com.homesos247.user.auth.entity.DeviceSession;
import com.homesos247.user.auth.entity.SessionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface DeviceSessionRepository extends JpaRepository<DeviceSession, UUID> {

    @Query("select ds from DeviceSession ds join fetch ds.user where ds.id = :sessionId")
    Optional<DeviceSession> findByIdWithUser(@Param("sessionId") UUID sessionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select ds from DeviceSession ds join fetch ds.user where ds.id = :sessionId")
    Optional<DeviceSession> findByIdWithUserForUpdate(@Param("sessionId") UUID sessionId);

    @Query("select ds from DeviceSession ds where ds.id = :sessionId and ds.user.id = :userId")
    Optional<DeviceSession> findByIdAndUserId(@Param("sessionId") UUID sessionId, @Param("userId") UUID userId);

    List<DeviceSession> findByUserIdOrderByLastActiveAtDescCreatedAtDesc(UUID userId);

    List<DeviceSession> findByUserIdAndStatus(UUID userId, SessionStatus status);

    @Query("""
            select ds from DeviceSession ds
            where ds.user.id = :userId and ds.status = :activeStatus
            order by ds.lastActiveAt desc
            """)
    List<DeviceSession> findActiveByUserId(
            @Param("userId") UUID userId,
            @Param("activeStatus") SessionStatus activeStatus);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update DeviceSession ds
            set ds.status = :newStatus, ds.revokedAt = :now, ds.revokedReason = :reason
            where ds.user.id = :userId and ds.status = :activeStatus
            """)
    int revokeAllActiveByUserId(
            @Param("userId") UUID userId,
            @Param("activeStatus") SessionStatus activeStatus,
            @Param("newStatus") SessionStatus newStatus,
            @Param("now") Instant now,
            @Param("reason") String reason);
}
