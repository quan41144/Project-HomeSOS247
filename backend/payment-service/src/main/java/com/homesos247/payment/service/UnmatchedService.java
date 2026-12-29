package com.homesos247.payment.service;

import com.homesos247.common.dto.PageResponse;
import com.homesos247.payment.domain.entity.UnmatchedBankTransfer;
import com.homesos247.payment.domain.enums.PaymentTypes.UnmatchedStatus;
import com.homesos247.payment.dto.PaymentDtos.ResolveUnmatchedRequest;
import com.homesos247.payment.dto.PaymentDtos.UnmatchedTransferResponse;
import com.homesos247.payment.exception.PaymentException;
import com.homesos247.payment.repository.UnmatchedBankTransferRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Service
public class UnmatchedService {

    private final UnmatchedBankTransferRepository repository;
    private final Clock clock;

    public UnmatchedService(UnmatchedBankTransferRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResponse<UnmatchedTransferResponse> list(UnmatchedStatus status, int page, int size) {
        int safeSize = size <= 0 ? 20 : Math.min(size, 100);
        Pageable pageable = PageRequest.of(Math.max(0, page), safeSize);
        Page<UnmatchedBankTransfer> result = status == null
                ? repository.findAllByOrderByCreatedAtDesc(pageable)
                : repository.findByStatusOrderByCreatedAtDesc(status, pageable);
        return PageResponse.of(
                result.getContent().stream().map(UnmatchedService::toResponse).toList(),
                result.getNumber(),
                result.getSize(),
                result.getTotalElements()
        );
    }

    @Transactional
    public UnmatchedTransferResponse resolve(UUID id, ResolveUnmatchedRequest request, UUID adminId) {
        if (request.status() == null || request.status() == UnmatchedStatus.PENDING) {
            throw PaymentException.badRequest("INVALID_STATUS", "Chỉ được chuyển sang RESOLVED hoặc IGNORED");
        }
        UnmatchedBankTransfer entity = repository.findByIdForUpdate(id)
                .orElseThrow(() -> PaymentException.notFound("UNMATCHED_NOT_FOUND", "Không tìm thấy giao dịch chưa khớp"));
        if (entity.getStatus() != UnmatchedStatus.PENDING) {
            throw PaymentException.conflict("INVALID_STATE", "Giao dịch đã được xử lý trước đó",
                    java.util.Map.of("currentStatus", entity.getStatus().name()));
        }
        Instant now = clock.instant();
        entity.setStatus(request.status());
        entity.setNote(request.note());
        entity.setResolvedBy(adminId);
        entity.setResolvedAt(now);
        repository.save(entity);
        return toResponse(entity);
    }

    public static UnmatchedTransferResponse toResponse(UnmatchedBankTransfer entity) {
        return new UnmatchedTransferResponse(
                entity.getId(),
                entity.getBankTransferId(),
                entity.getProvider().name(),
                entity.getProviderTxId(),
                entity.getAmount(),
                entity.getContent(),
                entity.getReason().name(),
                entity.getStatus().name(),
                entity.getNote(),
                entity.getResolvedBy(),
                entity.getResolvedAt(),
                entity.getCreatedAt()
        );
    }
}
