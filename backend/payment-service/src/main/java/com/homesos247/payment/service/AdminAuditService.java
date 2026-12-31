package com.homesos247.payment.service;

import com.homesos247.common.dto.PageResponse;
import com.homesos247.payment.domain.entity.BankTransfer;
import com.homesos247.payment.domain.entity.PaymentWebhookEvent;
import com.homesos247.payment.domain.enums.PaymentTypes.MatchStatus;
import com.homesos247.payment.domain.enums.PaymentTypes.Provider;
import com.homesos247.payment.dto.PaymentDtos.BankTransferResponse;
import com.homesos247.payment.dto.PaymentDtos.WebhookEventResponse;
import com.homesos247.payment.exception.PaymentException;
import com.homesos247.payment.repository.BankTransferRepository;
import com.homesos247.payment.repository.PaymentWebhookEventRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

/** API đọc dữ liệu đối soát webhook cho ADMIN (không cần truy cập DB bằng SQL). */
@Service
public class AdminAuditService {

    private final BankTransferRepository bankTransferRepository;
    private final PaymentWebhookEventRepository webhookEventRepository;

    public AdminAuditService(
            BankTransferRepository bankTransferRepository,
            PaymentWebhookEventRepository webhookEventRepository
    ) {
        this.bankTransferRepository = bankTransferRepository;
        this.webhookEventRepository = webhookEventRepository;
    }

    @Transactional(readOnly = true)
    public PageResponse<BankTransferResponse> listBankTransfers(
            Provider provider,
            MatchStatus matchStatus,
            int page,
            int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(0, page), safeSize(size));
        Page<BankTransfer> result;
        if (provider != null && matchStatus != null) {
            result = bankTransferRepository.findByProviderAndMatchStatusOrderByCreatedAtDesc(provider, matchStatus, pageable);
        } else if (provider != null) {
            result = bankTransferRepository.findByProviderOrderByCreatedAtDesc(provider, pageable);
        } else if (matchStatus != null) {
            result = bankTransferRepository.findByMatchStatusOrderByCreatedAtDesc(matchStatus, pageable);
        } else {
            result = bankTransferRepository.findAllByOrderByCreatedAtDesc(pageable);
        }
        return PageResponse.of(
                result.getContent().stream().map(t -> toBankTransferResponse(t, false)).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public BankTransferResponse getBankTransfer(UUID id) {
        BankTransfer transfer = bankTransferRepository.findById(id)
                .orElseThrow(() -> PaymentException.notFound("BANK_TRANSFER_NOT_FOUND", "Không tìm thấy giao dịch ngân hàng"));
        return toBankTransferResponse(transfer, true);
    }

    @Transactional(readOnly = true)
    public PageResponse<WebhookEventResponse> listWebhookEvents(
            Provider provider,
            String providerTxId,
            int page,
            int size
    ) {
        Pageable pageable = PageRequest.of(Math.max(0, page), safeSize(size));
        Page<PaymentWebhookEvent> result;
        boolean hasTx = providerTxId != null && !providerTxId.isBlank();
        String tx = hasTx ? providerTxId.trim() : null;
        if (provider != null && hasTx) {
            result = webhookEventRepository.findByProviderAndProviderTxIdOrderByReceivedAtDesc(provider, tx, pageable);
        } else if (provider != null) {
            result = webhookEventRepository.findByProviderOrderByReceivedAtDesc(provider, pageable);
        } else if (hasTx) {
            result = webhookEventRepository.findByProviderTxIdOrderByReceivedAtDesc(tx, pageable);
        } else {
            result = webhookEventRepository.findAllByOrderByReceivedAtDesc(pageable);
        }
        return PageResponse.of(
                result.getContent().stream().map(e -> toWebhookEventResponse(e, false)).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public WebhookEventResponse getWebhookEvent(UUID id) {
        PaymentWebhookEvent event = webhookEventRepository.findById(id)
                .orElseThrow(() -> PaymentException.notFound("WEBHOOK_EVENT_NOT_FOUND", "Không tìm thấy sự kiện webhook"));
        return toWebhookEventResponse(event, true);
    }

    private static int safeSize(int size) {
        return size <= 0 ? 20 : Math.min(size, 100);
    }

    private static BankTransferResponse toBankTransferResponse(BankTransfer t, boolean includeRawPayload) {
        return new BankTransferResponse(
                t.getId(),
                t.getProvider().name(),
                t.getProviderTxId(),
                t.getTransferType().name(),
                t.getAmount(),
                t.getContent(),
                t.getAccountNumber(),
                t.getTransferTime(),
                t.getMatchStatus().name(),
                t.getMatchedVietqrCodeId(),
                t.getMatchedPaymentId(),
                t.getProcessedAt(),
                t.getCreatedAt(),
                includeRawPayload ? t.getRawPayload() : null
        );
    }

    private static WebhookEventResponse toWebhookEventResponse(PaymentWebhookEvent e, boolean includeRawPayload) {
        return new WebhookEventResponse(
                e.getId(),
                e.getProvider().name(),
                e.getEventKey(),
                e.getProviderTxId(),
                e.getEventType(),
                Boolean.TRUE.equals(e.getSignatureValid()),
                e.getBankTransferId(),
                e.getReceivedAt(),
                includeRawPayload ? e.getRawPayload() : null
        );
    }
}
