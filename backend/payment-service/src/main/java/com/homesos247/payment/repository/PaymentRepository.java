package com.homesos247.payment.repository;

import com.homesos247.payment.domain.entity.Payment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> findByIdForUpdate(@Param("id") UUID id);

    @Query("""
            select coalesce(sum(p.amount - p.refundedAmount), 0)
            from Payment p
            where p.method = :method and p.status in :statuses
              and p.cashAdminReconciledAt is not null
              and p.cashAdminReconciledAt >= :from and p.cashAdminReconciledAt < :to
            """)
    long sumCashReconciledAmount(
            @Param("method") com.homesos247.payment.domain.enums.PaymentTypes.PaymentMethod method,
            @Param("statuses") java.util.Collection<com.homesos247.payment.domain.enums.PaymentTypes.PaymentStatus> statuses,
            @Param("from") java.time.Instant from,
            @Param("to") java.time.Instant to
    );
}
