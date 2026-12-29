package com.homesos247.payment.domain.entity;

import com.homesos247.payment.domain.enums.PaymentTypes.CounterAccount;
import com.homesos247.payment.domain.enums.PaymentTypes.Direction;
import com.homesos247.payment.domain.enums.PaymentTypes.Pocket;
import com.homesos247.payment.domain.enums.PaymentTypes.TransactionType;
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
@Table(name = "wallet_transactions")
@Getter
@Setter
@NoArgsConstructor
public class WalletTransaction {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "wallet_id", nullable = false)
    private UUID walletId;

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Enumerated(EnumType.STRING)
    @Column(name = "transaction_type", nullable = false, length = 32)
    private TransactionType transactionType;

    @Enumerated(EnumType.STRING)
    @Column(name = "pocket", nullable = false, length = 10)
    private Pocket pocket;

    @Enumerated(EnumType.STRING)
    @Column(name = "direction", nullable = false, length = 10)
    private Direction direction;

    @Column(name = "amount", nullable = false)
    private Long amount;

    @Column(name = "balance_after_real", nullable = false)
    private Long balanceAfterReal;

    @Column(name = "balance_after_demo", nullable = false)
    private Long balanceAfterDemo;

    @Column(name = "entry_group_id", nullable = false)
    private UUID entryGroupId;

    @Enumerated(EnumType.STRING)
    @Column(name = "counter_account", nullable = false, length = 40)
    private CounterAccount counterAccount;

    @Column(name = "payment_id")
    private UUID paymentId;

    @Column(name = "payment_refund_id")
    private UUID paymentRefundId;

    @Column(name = "bank_transfer_id")
    private UUID bankTransferId;

    @Column(name = "created_by")
    private UUID createdBy;

    @Column(name = "note")
    private String note;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
        if (entryGroupId == null) entryGroupId = UUID.randomUUID();
    }
}
