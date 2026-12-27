package com.homesos247.user.auth.repository;

import com.homesos247.user.auth.entity.RefreshToken;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RefreshTokenRepository extends JpaRepository<RefreshToken, UUID> {

    @Query("select rt from RefreshToken rt join fetch rt.user left join fetch rt.session where rt.tokenHash = :tokenHash")
    Optional<RefreshToken> findByTokenHashWithUser(@Param("tokenHash") String tokenHash);

    /**
     * Dùng cho luồng refresh xoay vòng: khóa dòng refresh token (SELECT ... FOR UPDATE)
     * để hai request đồng thời với cùng token không thể cùng thấy revoked_at = null
     * rồi phát hành 2 chuỗi token mới.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select rt from RefreshToken rt join fetch rt.user left join fetch rt.session where rt.tokenHash = :tokenHash")
    Optional<RefreshToken> findByTokenHashWithUserForUpdate(@Param("tokenHash") String tokenHash);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update RefreshToken rt
            set rt.revokedAt = :now, rt.revokedReason = :reason
            where rt.user.id = :userId and rt.revokedAt is null
            """)
    int revokeAllActiveByUserId(
            @Param("userId") UUID userId,
            @Param("now") Instant now,
            @Param("reason") String reason);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update RefreshToken rt
            set rt.revokedAt = :now, rt.revokedReason = :reason
            where rt.session.id = :sessionId and rt.revokedAt is null
            """)
    int revokeAllActiveBySessionId(
            @Param("sessionId") UUID sessionId,
            @Param("now") Instant now,
            @Param("reason") String reason);
}
