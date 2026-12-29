package com.homesos247.payment.domain.entity;

import com.homesos247.payment.domain.enums.PaymentTypes.Provider;
import com.homesos247.payment.domain.enums.PaymentTypes.UnmatchedReason;
import com.homesos247.payment.domain.enums.PaymentTypes.UnmatchedStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "unmatched_bank_transfers")
@Getter
@Setter
@NoArgsConstructor
public class UnmatchedBankTransfer {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "bank_transfer_id", nullable = false, unique = true)
    private UUID bankTransferId;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, length = 20)
    private Provider provider;

    @Column(name = "provider_tx_id", nullable = false, length = 128)
    private String providerTxId;

    @Column(name = "amount", nullable = false)
    private Long amount;

    @Column(name = "content")
    private String content;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, length = 40)
    private UnmatchedReason reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private UnmatchedStatus status = UnmatchedStatus.PENDING;

    @Column(name = "note")
    private String note;

    @Column(name = "resolved_by")
    private UUID resolvedBy;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
        if (status == null) status = UnmatchedStatus.PENDING;
    }
}
