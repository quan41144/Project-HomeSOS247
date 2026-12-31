package com.homesos247.payment.service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.homesos247.payment.config.PaymentProperties;
import com.homesos247.payment.domain.entity.BankTransfer;
import com.homesos247.payment.domain.entity.Payment;
import com.homesos247.payment.domain.entity.PaymentAllocation;
import com.homesos247.payment.domain.entity.PaymentWebhookEvent;
import com.homesos247.payment.domain.entity.UnmatchedBankTransfer;
import com.homesos247.payment.domain.entity.VietQrPaymentCode;
import com.homesos247.payment.domain.entity.Wallet;
import com.homesos247.payment.domain.enums.PaymentTypes.MatchStatus;
import com.homesos247.payment.domain.enums.PaymentTypes.PaymentPurpose;
import com.homesos247.payment.domain.enums.PaymentTypes.PaymentStatus;
import com.homesos247.payment.domain.enums.PaymentTypes.Pocket;
import com.homesos247.payment.domain.enums.PaymentTypes.Provider;
import com.homesos247.payment.domain.enums.PaymentTypes.TransferType;
import com.homesos247.payment.domain.enums.PaymentTypes.TransactionType;
import com.homesos247.payment.domain.enums.PaymentTypes.UnmatchedReason;
import com.homesos247.payment.domain.enums.PaymentTypes.UnmatchedStatus;
import com.homesos247.payment.domain.enums.PaymentTypes.VietQrStatus;
import com.homesos247.payment.dto.PaymentDtos.SimulateWebhookRequest;
import com.homesos247.payment.dto.PaymentDtos.WebhookResponse;
import com.homesos247.payment.exception.PaymentException;
import com.homesos247.payment.repository.BankTransferRepository;
import com.homesos247.payment.repository.PaymentAllocationRepository;
import com.homesos247.payment.repository.PaymentRepository;
import com.homesos247.payment.repository.PaymentWebhookEventRepository;
import com.homesos247.payment.repository.UnmatchedBankTransferRepository;
import com.homesos247.payment.repository.VietQrPaymentCodeRepository;
import com.homesos247.payment.service.WebhookSignatureVerifier.VerifiedWebhook;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class WebhookService {

    private static final Logger log = LoggerFactory.getLogger(WebhookService.class);

    private final WebhookSignatureVerifier signatureVerifier;
    private final BankTransferRepository bankTransferRepository;
    private final PaymentWebhookEventRepository webhookEventRepository;
    private final UnmatchedBankTransferRepository unmatchedRepository;
    private final VietQrPaymentCodeRepository vietQrCodeRepository;
    private final PaymentRepository paymentRepository;
    private final PaymentAllocationRepository allocationRepository;
    private final WalletService walletService;
    private final LedgerService ledgerService;
    private final OutboxService outboxService;
    private final PaymentProperties properties;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final MeterRegistry meterRegistry;

    public WebhookService(
            WebhookSignatureVerifier signatureVerifier,
            BankTransferRepository bankTransferRepository,
            PaymentWebhookEventRepository webhookEventRepository,
            UnmatchedBankTransferRepository unmatchedRepository,
            VietQrPaymentCodeRepository vietQrCodeRepository,
            PaymentRepository paymentRepository,
            PaymentAllocationRepository allocationRepository,
            WalletService walletService,
            LedgerService ledgerService,
            OutboxService outboxService,
            PaymentProperties properties,
            ObjectMapper objectMapper,
            Clock clock,
            MeterRegistry meterRegistry
    ) {
        this.signatureVerifier = signatureVerifier;
        this.bankTransferRepository = bankTransferRepository;
        this.webhookEventRepository = webhookEventRepository;
        this.unmatchedRepository = unmatchedRepository;
        this.vietQrCodeRepository = vietQrCodeRepository;
        this.paymentRepository = paymentRepository;
        this.allocationRepository = allocationRepository;
        this.walletService = walletService;
        this.ledgerService = ledgerService;
        this.outboxService = outboxService;
        this.properties = properties;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.meterRegistry = meterRegistry;
    }

    @Transactional
    public WebhookResponse process(String providerSegment, Map<String, String> headers, String rawBody) {
        VerifiedWebhook verified;
        try {
            verified = signatureVerifier.verifyAndParse(providerSegment, headers, rawBody);
        } catch (PaymentException ex) {
            if ("INVALID_WEBHOOK_SIGNATURE".equals(ex.getErrorCode())
                    || "WEBHOOK_TIMESTAMP_EXPIRED".equals(ex.getErrorCode())
                    || "WEBHOOK_NOT_CONFIGURED".equals(ex.getErrorCode())) {
                meterRegistry.counter("payment_webhook_signature_invalid_total",
                        "provider", providerSegment == null ? "unknown" : providerSegment.toLowerCase()).increment();
                log.warn("Từ chối webhook provider={} reason={}", providerSegment, ex.getErrorCode());
            }
            throw ex;
        }
        return processVerified(verified, rawBody);
    }

    /** Chỉ dùng cho endpoint mô phỏng nội bộ (flag simulation-enabled=true), không mở ra Internet. */
    @Transactional
    public WebhookResponse simulate(SimulateWebhookRequest request) {
        if (!properties.getWebhook().isSimulationEnabled()) {
            throw PaymentException.forbidden("SIMULATION_DISABLED", "Chức năng giả lập webhook đang tắt");
        }
        Provider provider;
        try {
            provider = Provider.valueOf(request.provider().trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw PaymentException.badRequest("UNSUPPORTED_PROVIDER", "Provider không hỗ trợ: " + request.provider());
        }
        TransferType type = "OUT".equalsIgnoreCase(request.transferType()) ? TransferType.OUT : TransferType.IN;
        Instant transferTime = request.transferTime() == null ? clock.instant() : request.transferTime();
        String eventKey = (request.eventKey() == null || request.eventKey().isBlank())
                ? provider.name().toLowerCase() + ":" + request.providerTxId() + ":" + request.amount()
                : request.eventKey();
        if (eventKey.length() > 160) {
            eventKey = IdempotencyService.sha256Hex(eventKey);
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("id", request.providerTxId());
        payload.put("referenceCode", request.providerTxId());
        payload.put("transferAmount", request.amount());
        payload.put("amount", request.amount());
        payload.put("content", request.content());
        payload.put("description", request.content());
        payload.put("accountNumber", request.accountNumber());
        payload.put("transferType", type.name().toLowerCase());
        payload.put("transactionDate", transferTime.toString());
        payload.put("simulated", true);

        VerifiedWebhook verified = new VerifiedWebhook(
                provider,
                request.providerTxId(),
                eventKey,
                "SIMULATED_" + provider.name(),
                type,
                request.amount(),
                request.content(),
                request.accountNumber(),
                transferTime
        );
        return processVerified(verified, toJson(payload));
    }

    private WebhookResponse processVerified(VerifiedWebhook w, String rawBody) {
        Instant now = clock.instant();

        int eventInserted = webhookEventRepository.insertIfAbsent(
                w.provider().name(), w.eventKey(), w.providerTxId(), w.eventType(), rawBody, now);
        if (eventInserted == 0) {
            meterRegistry.counter("payment_webhook_duplicate_total", "provider", w.provider().name()).increment();
            log.info("Webhook duplicate event provider={} providerTxId={} eventKey={} status=DUPLICATE_EVENT",
                    w.provider(), w.providerTxId(), w.eventKey());
            return new WebhookResponse(true, true, "DUPLICATE_EVENT", "DUPLICATE",
                    "Sự kiện webhook đã được ghi nhận trước đó", null, null, null);
        }

        int transferInserted = bankTransferRepository.insertIfAbsent(
                w.provider().name(), w.providerTxId(), w.transferType().name(), w.amount(),
                w.content(), w.accountNumber(), w.transferTime(), rawBody, now);
        if (transferInserted == 0) {
            BankTransfer existing = bankTransferRepository
                    .findByProviderAndProviderTxId(w.provider(), w.providerTxId()).orElse(null);
            linkWebhookEvent(w, existing == null ? null : existing.getId());
            meterRegistry.counter("payment_webhook_duplicate_total", "provider", w.provider().name()).increment();
            log.info("Webhook duplicate provider_tx_id provider={} providerTxId={} bankTransferId={} paymentId={} matchStatus={}",
                    w.provider(), w.providerTxId(),
                    existing == null ? null : existing.getId(),
                    existing == null ? null : existing.getMatchedPaymentId(),
                    existing == null ? "UNKNOWN" : existing.getMatchStatus());
            return new WebhookResponse(true, true, "DUPLICATE", existing == null ? "DUPLICATE" : existing.getMatchStatus().name(),
                    "Giao dịch đã được xử lý trước đó (chống trùng provider_tx_id)",
                    existing == null ? null : existing.getId(),
                    existing == null ? null : existing.getMatchedPaymentId(),
                    "DUPLICATE_PROVIDER_TX_ID");
        }

        BankTransfer transfer = bankTransferRepository
                .findByProviderAndProviderTxId(w.provider(), w.providerTxId()).orElseThrow();
        linkWebhookEvent(w, transfer.getId());
        meterRegistry.counter("payment_webhook_received_total", "provider", w.provider().name()).increment();

        if (w.transferType() == TransferType.OUT) {
            transfer.setProcessedAt(now);
            bankTransferRepository.save(transfer);
            log.info("Bỏ qua webhook tiền ra provider={} providerTxId={} bankTransferId={} amount={}",
                    w.provider(), w.providerTxId(), transfer.getId(), w.amount());
            return new WebhookResponse(true, false, "IGNORED_OUTGOING", MatchStatus.UNMATCHED.name(),
                    "Bỏ qua giao dịch tiền ra (chỉ xử lý tiền vào)", transfer.getId(), null, "OUTGOING");
        }

        String paymentCode = WebhookSignatureVerifier.extractPaymentCode(w.content());
        if (paymentCode == null) {
            return handleUnmatched(transfer, UnmatchedReason.INVALID_CONTENT,
                    "Nội dung chuyển khoản không chứa payment_code HS247 hợp lệ");
        }

        Optional<VietQrPaymentCode> codeOpt = vietQrCodeRepository.findByPaymentCodeForUpdate(paymentCode);
        if (codeOpt.isEmpty()) {
            return handleUnmatched(transfer, UnmatchedReason.CODE_NOT_FOUND,
                    "Không tìm thấy mã VietQR " + paymentCode);
        }
        VietQrPaymentCode code = codeOpt.get();

        if (code.getStatus() == VietQrStatus.PAID) {
            return handleUnmatched(transfer, UnmatchedReason.ALREADY_PAID,
                    "Mã VietQR " + paymentCode + " đã được thanh toán trước đó");
        }

        Instant effectiveTransferTime = w.transferTime() == null ? now : w.transferTime();
        boolean expiredOrCancelled = code.getStatus() == VietQrStatus.EXPIRED
                || code.getStatus() == VietQrStatus.CANCELLED
                || effectiveTransferTime.isAfter(code.getExpiresAt());

        if (expiredOrCancelled) {
            if (code.getStatus() == VietQrStatus.PENDING) {
                code.setStatus(VietQrStatus.EXPIRED);
                vietQrCodeRepository.save(code);
            }
            return handleLatePaymentRefund(transfer, code, w, now);
        }

        if (code.getAmount() != w.amount()) {
            return handleUnmatched(transfer, UnmatchedReason.AMOUNT_MISMATCH,
                    "Số tiền nhận " + w.amount() + " khác số tiền yêu cầu " + code.getAmount());
        }

        return handleMatched(transfer, code, w, now);
    }

    private WebhookResponse handleMatched(BankTransfer transfer, VietQrPaymentCode code, VerifiedWebhook w, Instant now) {
        Wallet wallet = walletService.lockOrCreateWallet(code.getUserId());
        Payment payment = paymentRepository.findByIdForUpdate(code.getPaymentId())
                .orElseThrow(() -> PaymentException.notFound("PAYMENT_NOT_FOUND", "Không tìm thấy payment của mã VietQR"));
        if (payment.getStatus() != PaymentStatus.PENDING) {
            return handleUnmatched(transfer, UnmatchedReason.ALREADY_PAID,
                    "Payment " + payment.getId() + " không còn ở trạng thái PENDING");
        }

        UUID entryGroupId = UUID.randomUUID();
        if (code.getPurpose() == PaymentPurpose.WALLET_TOPUP) {
            ledgerService.record(wallet, TransactionType.TOPUP_VIETQR, w.amount(), entryGroupId,
                    payment.getId(), null, transfer.getId(), null,
                    "Nạp ví qua VietQR " + code.getPaymentCode());
        } else {
            // ORDER_PAYMENT qua VietQR: 2 bút toán trong cùng entry_group_id để sổ cái cân bằng
            // và doanh thu thực thu ghi nhận từ REAL_PAYMENT.
            ledgerService.record(wallet, TransactionType.TOPUP_VIETQR, w.amount(), entryGroupId,
                    payment.getId(), null, transfer.getId(), null,
                    "Tiền vào VietQR đơn hàng " + payment.getOrderId());
            ledgerService.record(wallet, TransactionType.REAL_PAYMENT, w.amount(), entryGroupId,
                    payment.getId(), null, transfer.getId(), null,
                    "Thanh toán đơn hàng qua VietQR " + payment.getOrderId());
            PaymentAllocation allocation = allocationRepository
                    .findByPaymentIdAndPocket(payment.getId(), Pocket.REAL)
                    .orElseGet(() -> {
                        PaymentAllocation a = new PaymentAllocation();
                        a.setPaymentId(payment.getId());
                        a.setWalletId(wallet.getId());
                        a.setPocket(Pocket.REAL);
                        a.setRefundedAmount(0L);
                        return a;
                    });
            allocation.setAmount(w.amount());
            allocation.setCreatedAt(allocation.getCreatedAt() == null ? now : allocation.getCreatedAt());
            allocationRepository.save(allocation);
        }

        payment.setStatus(PaymentStatus.COMPLETED);
        payment.setPaidAt(now);
        paymentRepository.save(payment);

        code.setStatus(VietQrStatus.PAID);
        code.setPaidAt(now);
        vietQrCodeRepository.save(code);

        transfer.setMatchStatus(MatchStatus.MATCHED);
        transfer.setMatchedVietqrCodeId(code.getId());
        transfer.setMatchedPaymentId(payment.getId());
        transfer.setProcessedAt(now);
        bankTransferRepository.save(transfer);

        outboxService.enqueue("PAYMENT", payment.getId(), "PAYMENT_COMPLETED", Map.of(
                "paymentId", payment.getId().toString(),
                "userId", payment.getUserId().toString(),
                "amount", payment.getAmount(),
                "method", payment.getMethod().name(),
                "provider", w.provider().name(),
                "providerTxId", w.providerTxId()
        ));
        meterRegistry.counter("payment_webhook_matched_total",
                "provider", w.provider().name(), "purpose", code.getPurpose().name()).increment();
        log.info("Webhook matched provider={} providerTxId={} paymentCode={} paymentId={} bankTransferId={} purpose={} amount={}",
                w.provider(), w.providerTxId(), code.getPaymentCode(), payment.getId(),
                transfer.getId(), code.getPurpose(), w.amount());
        return new WebhookResponse(true, false, "MATCHED", MatchStatus.MATCHED.name(),
                "Khớp giao dịch thành công", transfer.getId(), payment.getId(), null);
    }

    private WebhookResponse handleLatePaymentRefund(
            BankTransfer transfer,
            VietQrPaymentCode code,
            VerifiedWebhook w,
            Instant now
    ) {
        Wallet wallet = walletService.lockOrCreateWallet(code.getUserId());
        ledgerService.record(wallet, TransactionType.LATE_PAYMENT_REFUND, w.amount(), UUID.randomUUID(),
                code.getPaymentId(), null, transfer.getId(), null,
                "Hoàn tiền chuyển trễ cho mã " + code.getPaymentCode());

        if (code.getPaymentId() != null) {
            paymentRepository.findByIdForUpdate(code.getPaymentId()).ifPresent(payment -> {
                if (payment.getStatus() == PaymentStatus.PENDING) {
                    payment.setStatus(PaymentStatus.EXPIRED);
                    paymentRepository.save(payment);
                }
            });
        }

        transfer.setMatchStatus(MatchStatus.LATE_REFUND);
        transfer.setMatchedVietqrCodeId(code.getId());
        transfer.setMatchedPaymentId(code.getPaymentId());
        transfer.setProcessedAt(now);
        bankTransferRepository.save(transfer);

        outboxService.enqueue("PAYMENT", transfer.getId(), "LATE_PAYMENT_REFUNDED", Map.of(
                "bankTransferId", transfer.getId().toString(),
                "userId", code.getUserId().toString(),
                "paymentCode", code.getPaymentCode(),
                "amount", w.amount(),
                "provider", w.provider().name(),
                "providerTxId", w.providerTxId()
        ));
        meterRegistry.counter("payment_webhook_late_refund_total", "provider", w.provider().name()).increment();
        log.warn("Thanh toán trễ -> hoàn real_balance provider={} providerTxId={} paymentCode={} paymentId={} bankTransferId={} amount={}",
                w.provider(), w.providerTxId(), code.getPaymentCode(), code.getPaymentId(), transfer.getId(), w.amount());
        return new WebhookResponse(true, false, "LATE_REFUND", MatchStatus.LATE_REFUND.name(),
                "Giao dịch về trễ sau khi mã hết hạn/hủy, đã hoàn vào số dư thật (LATE_PAYMENT_REFUND)",
                transfer.getId(), code.getPaymentId(), null);
    }

    private WebhookResponse handleUnmatched(BankTransfer transfer, UnmatchedReason reason, String note) {
        Instant now = clock.instant();
        transfer.setMatchStatus(MatchStatus.UNMATCHED);
        transfer.setProcessedAt(now);
        bankTransferRepository.save(transfer);

        UnmatchedBankTransfer unmatched = new UnmatchedBankTransfer();
        unmatched.setBankTransferId(transfer.getId());
        unmatched.setProvider(transfer.getProvider());
        unmatched.setProviderTxId(transfer.getProviderTxId());
        unmatched.setAmount(transfer.getAmount());
        unmatched.setContent(transfer.getContent());
        unmatched.setReason(reason);
        unmatched.setStatus(UnmatchedStatus.PENDING);
        unmatched.setNote(note);
        unmatched.setCreatedAt(now);
        unmatchedRepository.save(unmatched);

        meterRegistry.counter("payment_webhook_unmatched_total",
                "provider", transfer.getProvider().name(), "reason", reason.name()).increment();
        log.warn("Webhook unmatched provider={} providerTxId={} bankTransferId={} reason={} amount={} note={}",
                transfer.getProvider(), transfer.getProviderTxId(), transfer.getId(), reason, transfer.getAmount(), note);
        return new WebhookResponse(true, false, "UNMATCHED", MatchStatus.UNMATCHED.name(),
                "Giao dịch chưa khớp, đã ghi nhận để đối soát", transfer.getId(), null, reason.name());
    }

    private void linkWebhookEvent(VerifiedWebhook w, UUID bankTransferId) {
        if (bankTransferId == null) {
            return;
        }
        webhookEventRepository.findByProviderAndEventKey(w.provider(), w.eventKey()).ifPresent(event -> {
            event.setBankTransferId(bankTransferId);
            webhookEventRepository.save(event);
        });
    }

    private String toJson(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Không thể serialize webhook simulation payload", ex);
        }
    }
}
