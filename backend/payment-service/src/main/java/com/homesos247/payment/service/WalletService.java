package com.homesos247.payment.service;

import com.homesos247.common.dto.PageResponse;
import com.homesos247.payment.config.PaymentProperties;
import com.homesos247.payment.domain.entity.Wallet;
import com.homesos247.payment.domain.entity.WalletTransaction;
import com.homesos247.payment.domain.enums.PaymentTypes.TransactionType;
import com.homesos247.payment.dto.PaymentDtos.AdminCreditRequest;
import com.homesos247.payment.dto.PaymentDtos.AdminCreditResponse;
import com.homesos247.payment.dto.PaymentDtos.WalletResponse;
import com.homesos247.payment.dto.PaymentDtos.WalletTransactionResponse;
import com.homesos247.payment.exception.PaymentException;
import com.homesos247.payment.repository.WalletRepository;
import com.homesos247.payment.repository.WalletTransactionRepository;
import com.homesos247.payment.service.IdempotencyService.IdempotentResult;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.UUID;

@Service
public class WalletService {

    public static final String SCOPE_ADMIN_CREDIT = "admin.wallet.credit";

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository transactionRepository;
    private final LedgerService ledgerService;
    private final IdempotencyService idempotencyService;
    private final OutboxService outboxService;
    private final PaymentProperties properties;
    private final MeterRegistry meterRegistry;

    public WalletService(
            WalletRepository walletRepository,
            WalletTransactionRepository transactionRepository,
            LedgerService ledgerService,
            IdempotencyService idempotencyService,
            OutboxService outboxService,
            PaymentProperties properties,
            MeterRegistry meterRegistry
    ) {
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.ledgerService = ledgerService;
        this.idempotencyService = idempotencyService;
        this.outboxService = outboxService;
        this.properties = properties;
        this.meterRegistry = meterRegistry;
    }

    @Transactional
    public WalletResponse getOrCreateWallet(UUID userId) {
        walletRepository.insertIfAbsent(userId);
        Wallet wallet = walletRepository.findByUserId(userId)
                .orElseThrow(() -> PaymentException.notFound("WALLET_NOT_FOUND", "Không tìm thấy ví"));
        return toResponse(wallet);
    }

    /** Bắt buộc caller đang trong transaction và sẽ commit/rollback cùng giao dịch tiền. */
    @Transactional(propagation = Propagation.MANDATORY)
    public Wallet lockOrCreateWallet(UUID userId) {
        walletRepository.insertIfAbsent(userId);
        return walletRepository.findByUserIdForUpdate(userId)
                .orElseThrow(() -> PaymentException.notFound("WALLET_NOT_FOUND", "Không tìm thấy ví"));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public Wallet lockWalletById(UUID walletId) {
        return walletRepository.findByIdForUpdate(walletId)
                .orElseThrow(() -> PaymentException.notFound("WALLET_NOT_FOUND", "Không tìm thấy ví"));
    }

    @Transactional(readOnly = true)
    public PageResponse<WalletTransactionResponse> listMyTransactions(UUID userId, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), clampSize(size));
        return walletRepository.findByUserId(userId)
                .map(wallet -> mapTransactions(transactionRepository.findByWalletIdOrderByCreatedAtDesc(wallet.getId(), pageable)))
                .orElseGet(() -> PageResponse.of(java.util.List.of(), Math.max(0, page), clampSize(size), 0));
    }

    @Transactional(readOnly = true)
    public PageResponse<WalletTransactionResponse> listUserTransactions(UUID userId, int page, int size) {
        Pageable pageable = PageRequest.of(Math.max(0, page), clampSize(size));
        return mapTransactions(transactionRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable));
    }

    public IdempotentResult<AdminCreditResponse> adminCredit(
            UUID targetUserId,
            AdminCreditRequest request,
            UUID adminId,
            String idempotencyKey
    ) {
        long maxAmount = properties.getAdminCredit().getMaxSingleAmount();
        if (request.amount() > maxAmount) {
            throw PaymentException.badRequest(
                    "ADMIN_CREDIT_LIMIT_EXCEEDED",
                    "Số tiền cộng demo vượt hạn mức một lần (" + maxAmount + " VND)"
            );
        }
        Map<String, Object> payload = Map.of(
                "targetUserId", targetUserId.toString(),
                "amount", request.amount(),
                "note", request.note(),
                "adminId", adminId == null ? "" : adminId.toString()
        );
        return idempotencyService.execute(
                SCOPE_ADMIN_CREDIT,
                idempotencyKey,
                payload,
                AdminCreditResponse.class,
                () -> {
                    Wallet wallet = lockOrCreateWallet(targetUserId);
                    UUID entryGroupId = UUID.randomUUID();
                    WalletTransaction tx = ledgerService.record(
                            wallet,
                            TransactionType.ADMIN_CREDIT,
                            request.amount(),
                            entryGroupId,
                            null,
                            null,
                            null,
                            adminId,
                            request.note()
                    );
                    outboxService.enqueue("WALLET", wallet.getId(), "WALLET_ADMIN_CREDITED", Map.of(
                            "walletId", wallet.getId().toString(),
                            "userId", targetUserId.toString(),
                            "amount", request.amount(),
                            "demoBalanceAfter", wallet.getDemoBalance(),
                            "transactionId", tx.getId().toString(),
                            "createdBy", adminId == null ? "" : adminId.toString()
                    ));
                    meterRegistry.counter("payment_admin_credit_total").increment();
                    return new AdminCreditResponse(
                            wallet.getId(),
                            targetUserId,
                            wallet.getRealBalance(),
                            wallet.getDemoBalance(),
                            tx.getId(),
                            entryGroupId,
                            idempotencyKey
                    );
                }
        );
    }

    public static WalletResponse toResponse(Wallet wallet) {
        return new WalletResponse(
                wallet.getId(),
                wallet.getUserId(),
                wallet.getRealBalance(),
                wallet.getDemoBalance(),
                Math.addExact(wallet.getRealBalance(), wallet.getDemoBalance()),
                wallet.getUpdatedAt()
        );
    }

    public static WalletTransactionResponse toTransactionResponse(WalletTransaction tx) {
        return new WalletTransactionResponse(
                tx.getId(),
                tx.getTransactionType().name(),
                tx.getPocket().name(),
                tx.getDirection().name(),
                tx.getAmount(),
                tx.getBalanceAfterReal(),
                tx.getBalanceAfterDemo(),
                tx.getEntryGroupId(),
                tx.getCounterAccount().name(),
                tx.getPaymentId(),
                tx.getPaymentRefundId(),
                tx.getBankTransferId(),
                tx.getCreatedBy(),
                tx.getNote(),
                tx.getCreatedAt()
        );
    }

    private PageResponse<WalletTransactionResponse> mapTransactions(Page<WalletTransaction> page) {
        return PageResponse.of(
                page.getContent().stream().map(WalletService::toTransactionResponse).toList(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements()
        );
    }

    private int clampSize(int size) {
        if (size <= 0) return 20;
        return Math.min(size, 100);
    }
}
