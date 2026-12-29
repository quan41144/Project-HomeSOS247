package com.homesos247.payment.domain.entity;

import com.homesos247.payment.domain.enums.PaymentTypes.MatchStatus;
import com.homesos247.payment.domain.enums.PaymentTypes.Provider;
import com.homesos247.payment.domain.enums.PaymentTypes.TransferType;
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
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "bank_transfers")
@Getter
@Setter
@NoArgsConstructor
public class BankTransfer {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(name = "provider", nullable = false, length = 20)
    private Provider provider;

    @Column(name = "provider_tx_id", nullable = false, length = 128)
    private String providerTxId;

    @Enumerated(EnumType.STRING)
    @Column(name = "transfer_type", nullable = false, length = 10)
    private TransferType transferType;

    @Column(name = "amount", nullable = false)
    private Long amount;

    @Column(name = "content")
    private String content;

    @Column(name = "account_number", length = 64)
    private String accountNumber;

    @Column(name = "transfer_time")
    private Instant transferTime;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "raw_payload", nullable = false, columnDefinition = "jsonb")
    private String rawPayload;

    @Enumerated(EnumType.STRING)
    @Column(name = "match_status", nullable = false, length = 20)
    private MatchStatus matchStatus = MatchStatus.UNMATCHED;

    @Column(name = "matched_vietqr_code_id")
    private UUID matchedVietqrCodeId;

    @Column(name = "matched_payment_id")
    private UUID matchedPaymentId;

    @Column(name = "processed_at")
    private Instant processedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
        if (matchStatus == null) matchStatus = MatchStatus.UNMATCHED;
    }
}
