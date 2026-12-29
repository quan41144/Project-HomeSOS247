package com.homesos247.payment.repository;

import com.homesos247.payment.domain.entity.PaymentOutboxEvent;
import com.homesos247.payment.domain.enums.PaymentTypes.OutboxStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface PaymentOutboxEventRepository extends JpaRepository<PaymentOutboxEvent, UUID> {

    List<PaymentOutboxEvent> findTop50ByStatusOrderByCreatedAtAsc(OutboxStatus status);

    Page<PaymentOutboxEvent> findAllByOrderByCreatedAtDesc(Pageable pageable);

    @Modifying
    @Query("update PaymentOutboxEvent e set e.status = :status, e.publishedAt = :publishedAt where e.id = :id")
    int markPublished(@Param("id") UUID id, @Param("status") OutboxStatus status, @Param("publishedAt") Instant publishedAt);

    @Modifying
    @Query("update PaymentOutboxEvent e set e.status = :status, e.retryCount = e.retryCount + 1, e.lastError = :error where e.id = :id")
    int markFailed(@Param("id") UUID id, @Param("status") OutboxStatus status, @Param("error") String error);
}
