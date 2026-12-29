package com.homesos247.payment.service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.homesos247.payment.domain.entity.PaymentOutboxEvent;
import com.homesos247.payment.domain.enums.PaymentTypes.OutboxStatus;
import com.homesos247.payment.repository.PaymentOutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Transactional outbox: ghi sự kiện trong cùng transaction nghiệp vụ để không mất sự kiện khi commit.
 * Publisher hiện log + đánh dấu PUBLISHED (placeholder để nối Kafka/RabbitMQ/HTTP sau này).
 */
@Service
public class OutboxService {

    private static final Logger log = LoggerFactory.getLogger(OutboxService.class);

    private final PaymentOutboxEventRepository repository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public OutboxService(PaymentOutboxEventRepository repository, ObjectMapper objectMapper, Clock clock) {
        this.repository = repository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public PaymentOutboxEvent enqueue(String aggregateType, UUID aggregateId, String eventType, Map<String, Object> payload) {
        PaymentOutboxEvent event = new PaymentOutboxEvent();
        event.setAggregateType(aggregateType);
        event.setAggregateId(aggregateId);
        event.setEventType(eventType);
        event.setPayload(toJson(payload));
        event.setStatus(OutboxStatus.PENDING);
        event.setCreatedAt(clock.instant());
        return repository.save(event);
    }

    @Scheduled(fixedDelay = 5000)
    @Transactional
    public int publishPending() {
        List<PaymentOutboxEvent> pending = repository.findTop50ByStatusOrderByCreatedAtAsc(OutboxStatus.PENDING);
        Instant now = clock.instant();
        for (PaymentOutboxEvent event : pending) {
            // Điểm tích hợp message broker / webhook nội bộ sau này
            log.info("Outbox publish event={} aggregateType={} aggregateId={}",
                    event.getEventType(), event.getAggregateType(), event.getAggregateId());
            repository.markPublished(event.getId(), OutboxStatus.PUBLISHED, now);
        }
        return pending.size();
    }

    @Transactional(readOnly = true)
    public Page<PaymentOutboxEvent> list(Pageable pageable) {
        return repository.findAllByOrderByCreatedAtDesc(pageable);
    }

    private String toJson(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload == null ? Map.of() : payload);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Không thể serialize outbox payload", ex);
        }
    }
}
