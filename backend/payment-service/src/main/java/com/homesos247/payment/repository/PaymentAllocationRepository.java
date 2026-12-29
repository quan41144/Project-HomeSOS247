package com.homesos247.payment.repository;

import com.homesos247.payment.domain.entity.PaymentAllocation;
import com.homesos247.payment.domain.enums.PaymentTypes.Pocket;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface PaymentAllocationRepository extends JpaRepository<PaymentAllocation, UUID> {

    List<PaymentAllocation> findByPaymentId(UUID paymentId);

    Optional<PaymentAllocation> findByPaymentIdAndPocket(UUID paymentId, Pocket pocket);
}
