package com.homesos247.payment.repository;

import com.homesos247.payment.domain.entity.IdempotencyKey;
import com.homesos247.payment.domain.enums.PaymentTypes.IdempotencyStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface IdempotencyKeyRepository extends JpaRepository<IdempotencyKey, UUID> {

    Optional<IdempotencyKey> findByScopeAndIdempotencyKey(String scope, String idempotencyKey);

    @Modifying
    @Query("delete from IdempotencyKey k where k.expiresAt < :now")
    int deleteExpired(@Param("now") Instant now);

    @Modifying
    @Query("""
            update IdempotencyKey k
            set k.status = :status,
                k.responseStatus = :httpStatus,
                k.responseBody = :responseBody
            where k.scope = :scope and k.idempotencyKey = :idempotencyKey
            """)
    int markDone(
            @Param("scope") String scope,
            @Param("idempotencyKey") String idempotencyKey,
            @Param("status") IdempotencyStatus status,
            @Param("httpStatus") Integer httpStatus,
            @Param("responseBody") String responseBody
    );
}
