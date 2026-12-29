package com.homesos247.payment.repository;

import com.homesos247.payment.domain.entity.UnmatchedBankTransfer;
import com.homesos247.payment.domain.enums.PaymentTypes.Provider;
import com.homesos247.payment.domain.enums.PaymentTypes.UnmatchedStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface UnmatchedBankTransferRepository extends JpaRepository<UnmatchedBankTransfer, UUID> {

    Page<UnmatchedBankTransfer> findByStatusOrderByCreatedAtDesc(UnmatchedStatus status, Pageable pageable);

    Page<UnmatchedBankTransfer> findAllByOrderByCreatedAtDesc(Pageable pageable);

    long countByStatus(UnmatchedStatus status);

    boolean existsByProviderAndProviderTxId(Provider provider, String providerTxId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from UnmatchedBankTransfer u where u.id = :id")
    Optional<UnmatchedBankTransfer> findByIdForUpdate(@Param("id") UUID id);
}
