package com.homesos247.payment.repository;

import com.homesos247.payment.domain.entity.VietQrPaymentCode;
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

public interface VietQrPaymentCodeRepository extends JpaRepository<VietQrPaymentCode, UUID> {

    Optional<VietQrPaymentCode> findByPaymentCode(String paymentCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from VietQrPaymentCode v where v.paymentCode = :paymentCode")
    Optional<VietQrPaymentCode> findByPaymentCodeForUpdate(@Param("paymentCode") String paymentCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from VietQrPaymentCode v where v.id = :id")
    Optional<VietQrPaymentCode> findByIdForUpdate(@Param("id") UUID id);

    @Modifying
    @Query(value = """
            update vietqr_payment_codes
            set status = 'EXPIRED'
            where status = 'PENDING' and expires_at <= :now
            """, nativeQuery = true)
    int expirePending(@Param("now") Instant now);

    List<VietQrPaymentCode> findByUserIdOrderByCreatedAtDesc(UUID userId);
}
