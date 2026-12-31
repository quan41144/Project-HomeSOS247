package com.homesos247.payment.repository;

import com.homesos247.payment.domain.entity.BankTransfer;
import com.homesos247.payment.domain.enums.PaymentTypes.MatchStatus;
import com.homesos247.payment.domain.enums.PaymentTypes.Provider;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface BankTransferRepository extends JpaRepository<BankTransfer, UUID> {

    Optional<BankTransfer> findByProviderAndProviderTxId(Provider provider, String providerTxId);

    boolean existsByProviderAndProviderTxId(Provider provider, String providerTxId);

    Page<BankTransfer> findAllByOrderByCreatedAtDesc(Pageable pageable);

    Page<BankTransfer> findByProviderOrderByCreatedAtDesc(Provider provider, Pageable pageable);

    Page<BankTransfer> findByMatchStatusOrderByCreatedAtDesc(MatchStatus matchStatus, Pageable pageable);

    Page<BankTransfer> findByProviderAndMatchStatusOrderByCreatedAtDesc(
            Provider provider, MatchStatus matchStatus, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from BankTransfer b where b.id = :id")
    Optional<BankTransfer> findByIdForUpdate(@Param("id") UUID id);

    @Modifying
    @Query(value = """
            insert into bank_transfers (
                id, provider, provider_tx_id, transfer_type, amount, content,
                account_number, transfer_time, raw_payload, match_status, created_at
            ) values (
                gen_random_uuid(), :provider, :providerTxId, :transferType, :amount,
                cast(:content as text), cast(:accountNumber as varchar), cast(:transferTime as timestamptz),
                cast(:rawPayload as jsonb), 'UNMATCHED', :createdAt
            )
            on conflict (provider, provider_tx_id) do nothing
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("provider") String provider,
            @Param("providerTxId") String providerTxId,
            @Param("transferType") String transferType,
            @Param("amount") long amount,
            @Param("content") String content,
            @Param("accountNumber") String accountNumber,
            @Param("transferTime") java.time.Instant transferTime,
            @Param("rawPayload") String rawPayload,
            @Param("createdAt") java.time.Instant createdAt
    );
}
