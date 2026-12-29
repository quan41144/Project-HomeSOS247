package com.homesos247.payment.domain.entity;

import com.homesos247.payment.domain.enums.PaymentTypes.RefundDestination;
import com.homesos247.payment.domain.enums.PaymentTypes.RefundReason;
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
@Table(name = "payment_refunds")
@Getter
@Setter
@NoArgsConstructor
public class PaymentRefund {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "payment_id", nullable = false)
    private UUID paymentId;

    @Column(name = "idempotency_key", length = 120, unique = true)
    private String idempotencyKey;

    @Column(name = "amount", nullable = false)
    private Long amount;

    @Column(name = "refunded_real_amount", nullable = false)
    private Long refundedRealAmount = 0L;

    @Column(name = "refunded_demo_amount", nullable = false)
    private Long refundedDemoAmount = 0L;

    @Enumerated(EnumType.STRING)
    @Column(name = "reason", nullable = false, length = 40)
    private RefundReason reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "refund_destination", nullable = false, length = 20)
    private RefundDestination refundDestination;

    @Column(name = "status", nullable = false, length = 20)
    private String status = "COMPLETED";

    @Column(name = "refunded_by")
    private UUID refundedBy;

    @Column(name = "note")
    private String note;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        if (createdAt == null) createdAt = Instant.now();
        if (status == null) status = "COMPLETED";
        if (refundedRealAmount == null) refundedRealAmount = 0L;
        if (refundedDemoAmount == null) refundedDemoAmount = 0L;
    }
}
