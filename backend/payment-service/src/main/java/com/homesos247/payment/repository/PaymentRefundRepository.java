package com.homesos247.payment.repository;

import com.homesos247.payment.domain.entity.PaymentRefund;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentRefundRepository extends JpaRepository<PaymentRefund, UUID> {

    List<PaymentRefund> findByPaymentIdOrderByCreatedAtDesc(UUID paymentId);

    Optional<PaymentRefund> findByIdempotencyKey(String idempotencyKey);
}
