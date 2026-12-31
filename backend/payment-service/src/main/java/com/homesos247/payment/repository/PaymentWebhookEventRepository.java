package com.homesos247.payment.repository;

import com.homesos247.payment.domain.entity.PaymentWebhookEvent;
import com.homesos247.payment.domain.enums.PaymentTypes.Provider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface PaymentWebhookEventRepository extends JpaRepository<PaymentWebhookEvent, UUID> {

    Optional<PaymentWebhookEvent> findByProviderAndEventKey(Provider provider, String eventKey);

    boolean existsByProviderAndEventKey(Provider provider, String eventKey);

    Page<PaymentWebhookEvent> findAllByOrderByReceivedAtDesc(Pageable pageable);

    Page<PaymentWebhookEvent> findByProviderOrderByReceivedAtDesc(Provider provider, Pageable pageable);

    Page<PaymentWebhookEvent> findByProviderTxIdOrderByReceivedAtDesc(String providerTxId, Pageable pageable);

    Page<PaymentWebhookEvent> findByProviderAndProviderTxIdOrderByReceivedAtDesc(
            Provider provider, String providerTxId, Pageable pageable);

    @Modifying
    @Query(value = """
            insert into payment_webhook_events (
                id, provider, event_key, provider_tx_id, event_type, signature_valid, raw_payload, received_at
            ) values (
                gen_random_uuid(), :provider, :eventKey, :providerTxId, :eventType, true,
                cast(:rawPayload as jsonb), :receivedAt
            )
            on conflict (provider, event_key) do nothing
            """, nativeQuery = true)
    int insertIfAbsent(
            @Param("provider") String provider,
            @Param("eventKey") String eventKey,
            @Param("providerTxId") String providerTxId,
            @Param("eventType") String eventType,
            @Param("rawPayload") String rawPayload,
            @Param("receivedAt") java.time.Instant receivedAt
    );
}
