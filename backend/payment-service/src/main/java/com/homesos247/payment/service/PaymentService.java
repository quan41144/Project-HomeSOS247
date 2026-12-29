package com.homesos247.payment.service;

import com.homesos247.payment.domain.entity.Payment;
import com.homesos247.payment.domain.entity.PaymentAllocation;
import com.homesos247.payment.domain.entity.PaymentRefund;
import com.homesos247.payment.domain.entity.Wallet;
import com.homesos247.payment.domain.entity.WalletTransaction;
import com.homesos247.payment.domain.enums.PaymentTypes.OrderType;
import com.homesos247.payment.domain.enums.PaymentTypes.PaymentMethod;
import com.homesos247.payment.domain.enums.PaymentTypes.PaymentPurpose;
import com.homesos247.payment.domain.enums.PaymentTypes.PaymentStatus;
import com.homesos247.payment.domain.enums.PaymentTypes.Pocket;
import com.homesos247.payment.domain.enums.PaymentTypes.RefundDestination;
import com.homesos247.payment.domain.enums.PaymentTypes.RefundReason;
import com.homesos247.payment.domain.enums.PaymentTypes.TransactionType;
import com.homesos247.payment.dto.PaymentDtos.AllocationResponse;
import com.homesos247.payment.dto.PaymentDtos.ChargeRequest;
import com.homesos247.payment.dto.PaymentDtos.ChargeResponse;
import com.homesos247.payment.dto.PaymentDtos.PaymentRefundItem;
import com.homesos247.payment.dto.PaymentDtos.PaymentResponse;
import com.homesos247.payment.dto.PaymentDtos.RefundRequest;
import com.homesos247.payment.dto.PaymentDtos.RefundResponse;
import com.homesos247.payment.dto.PaymentDtos.VietQrResponse;
import com.homesos247.payment.dto.PaymentDtos.WalletPayRequest;
import com.homesos247.payment.exception.PaymentException;
import com.homesos247.payment.repository.PaymentAllocationRepository;
import com.homesos247.payment.repository.PaymentRefundRepository;
import com.homesos247.payment.repository.PaymentRepository;
import com.homesos247.payment.service.IdempotencyService.IdempotentResult;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class PaymentService {

    public static final String SCOPE_INTERNAL_CHARGE = "internal.payment.charge";
    public static final String SCOPE_INTERNAL_REFUND = "internal.payment.refund";
    public static final String SCOPE_PUBLIC_WALLET_PAY = "public.payment.wallet_pay";

    private final PaymentRepository paymentRepository;
    private final PaymentAllocationRepository allocationRepository;
    private final PaymentRefundRepository refundRepository;
    private final WalletService walletService;
    private final LedgerService ledgerService;
    private final VietQrService vietQrService;
    private final IdempotencyService idempotencyService;
    private final OutboxService outboxService;
    private final Clock clock;
    private final MeterRegistry meterRegistry;

    public PaymentService(
            PaymentRepository paymentRepository,
            PaymentAllocationRepository allocationRepository,
            PaymentRefundRepository refundRepository,
            WalletService walletService,
            LedgerService ledgerService,
            VietQrService vietQrService,
            IdempotencyService idempotencyService,
            OutboxService outboxService,
            Clock clock,
            MeterRegistry meterRegistry
    ) {
        this.paymentRepository = paymentRepository;
        this.allocationRepository = allocationRepository;
        this.refundRepository = refundRepository;
        this.walletService = walletService;
        this.ledgerService = ledgerService;
        this.vietQrService = vietQrService;
        this.idempotencyService = idempotencyService;
        this.outboxService = outboxService;
        this.clock = clock;
        this.meterRegistry = meterRegistry;
    }

    public IdempotentResult<ChargeResponse> chargeInternal(ChargeRequest request, String idempotencyKey) {
        validateOrderPayment(request);
        return idempotencyService.execute(
                SCOPE_INTERNAL_CHARGE,
                idempotencyKey,
                request,
                ChargeResponse.class,
                () -> doCharge(request, SCOPE_INTERNAL_CHARGE, idempotencyKey)
        );
    }

    public IdempotentResult<ChargeResponse> payWalletPublic(
            UUID userId,
            WalletPayRequest request,
            String idempotencyKey
    ) {
        String key = (idempotencyKey == null || idempotencyKey.isBlank())
                ? UUID.randomUUID().toString()
                : idempotencyKey.trim();
        ChargeRequest charge = new ChargeRequest(
                userId,
                PaymentPurpose.ORDER_PAYMENT,
                PaymentMethod.WALLET,
                request.amount(),
                request.orderId(),
                request.orderType(),
                null,
                request.note()
        );
        validateOrderPayment(charge);
        return idempotencyService.execute(
                SCOPE_PUBLIC_WALLET_PAY,
                key,
                charge,
                ChargeResponse.class,
                () -> doCharge(charge, SCOPE_PUBLIC_WALLET_PAY, key)
        );
    }

    public IdempotentResult<RefundResponse> refundInternal(RefundRequest request, String idempotencyKey) {
        return idempotencyService.execute(
                SCOPE_INTERNAL_REFUND,
                idempotencyKey,
                request,
                RefundResponse.class,
                () -> doRefund(request, idempotencyKey)
        );
    }

    private ChargeResponse doCharge(ChargeRequest req, String scope, String key) {
        String paymentKey = paymentIdempotencyKey(scope, key);
        return switch (req.method()) {
            case WALLET -> payWithWallet(req, paymentKey);
            case VIETQR -> {
                VietQrResponse qr = vietQrService.createOrderPaymentQr(
                        req.userId(), req.orderId(), req.orderType(), req.amount(), paymentKey);
                Payment payment = paymentRepository.findById(qr.paymentId()).orElseThrow();
                yield toChargeResponse(payment, List.of(), null, key, qr);
            }
            case CASH -> createPendingCashPayment(req, paymentKey, key);
        };
    }

    private ChargeResponse payWithWallet(ChargeRequest req, String paymentKey) {
        Wallet wallet = walletService.lockOrCreateWallet(req.userId());
        AllocationCalculator.AllocationPlan plan = AllocationCalculator.plan(
                wallet.getDemoBalance(), wallet.getRealBalance(), req.amount());

        if (plan.missingAmount() > 0) {
            meterRegistry.counter("payment_charge_total", "method", "WALLET", "status", "INSUFFICIENT_BALANCE").increment();
            throw PaymentException.conflict(
                    "INSUFFICIENT_BALANCE",
                    "Số dư ví không đủ để thanh toán",
                    Map.of(
                            "missingAmount", plan.missingAmount(),
                            "amount", req.amount(),
                            "demoBalance", wallet.getDemoBalance(),
                            "realBalance", wallet.getRealBalance()
                    )
            );
        }

        Instant now = clock.instant();
        Payment payment = new Payment();
        payment.setUserId(req.userId());
        payment.setOrderId(req.orderId());
        payment.setOrderType(req.orderType());
        payment.setPurpose(PaymentPurpose.ORDER_PAYMENT);
        payment.setMethod(PaymentMethod.WALLET);
        payment.setAmount(req.amount());
        payment.setRefundedAmount(0L);
        payment.setStatus(PaymentStatus.COMPLETED);
        payment.setIdempotencyKey(paymentKey);
        payment.setPaidAt(now);
        payment.setCreatedAt(now);
        payment.setUpdatedAt(now);
        payment = paymentRepository.saveAndFlush(payment);

        UUID entryGroupId = UUID.randomUUID();
        List<PaymentAllocation> allocations = new ArrayList<>();
        if (plan.demoUsed() > 0) {
            ledgerService.record(wallet, TransactionType.DEMO_CREDIT, plan.demoUsed(), entryGroupId,
                    payment.getId(), null, null, null, req.note());
            allocations.add(saveAllocation(payment, wallet, Pocket.DEMO, plan.demoUsed()));
        }
        if (plan.realUsed() > 0) {
            ledgerService.record(wallet, TransactionType.REAL_PAYMENT, plan.realUsed(), entryGroupId,
                    payment.getId(), null, null, null, req.note());
            allocations.add(saveAllocation(payment, wallet, Pocket.REAL, plan.realUsed()));
        }

        outboxService.enqueue("PAYMENT", payment.getId(), "PAYMENT_COMPLETED", Map.of(
                "paymentId", payment.getId().toString(),
                "userId", payment.getUserId().toString(),
                "orderId", payment.getOrderId().toString(),
                "orderType", payment.getOrderType().name(),
                "amount", payment.getAmount(),
                "demoUsed", plan.demoUsed(),
                "realUsed", plan.realUsed()
        ));
        meterRegistry.counter("payment_charge_total", "method", "WALLET", "status", "COMPLETED").increment();

        List<AllocationResponse> allocationResponses = allocations.stream()
                .map(a -> new AllocationResponse(a.getPocket().name(), a.getAmount(), a.getRefundedAmount()))
                .toList();
        return toChargeResponse(payment, allocationResponses, null, paymentKey, null);
    }

    private ChargeResponse createPendingCashPayment(ChargeRequest req, String paymentKey, String key) {
        Instant now = clock.instant();
        Payment payment = new Payment();
        payment.setUserId(req.userId());
        payment.setOrderId(req.orderId());
        payment.setOrderType(req.orderType());
        payment.setPurpose(PaymentPurpose.ORDER_PAYMENT);
        payment.setMethod(PaymentMethod.CASH);
        payment.setAmount(req.amount());
        payment.setRefundedAmount(0L);
        payment.setStatus(PaymentStatus.PENDING);
        payment.setIdempotencyKey(paymentKey);
        payment.setCreatedAt(now);
        payment.setUpdatedAt(now);
        payment = paymentRepository.saveAndFlush(payment);
        outboxService.enqueue("PAYMENT", payment.getId(), "PAYMENT_CASH_PENDING", Map.of(
                "paymentId", payment.getId().toString(),
                "userId", payment.getUserId().toString(),
                "amount", payment.getAmount()
        ));
        return toChargeResponse(payment, List.of(), null, key, null);
    }

    private RefundResponse doRefund(RefundRequest req, String key) {
        Payment payment = paymentRepository.findByIdForUpdate(req.paymentId())
                .orElseThrow(() -> PaymentException.notFound("PAYMENT_NOT_FOUND", "Không tìm thấy giao dịch thanh toán"));
        if (payment.getStatus() == PaymentStatus.REFUNDED) {
            throw PaymentException.conflict("PAYMENT_ALREADY_REFUNDED", "Giao dịch đã được hoàn toàn bộ", null);
        }
        if (payment.getStatus() != PaymentStatus.COMPLETED && payment.getStatus() != PaymentStatus.PARTIALLY_REFUNDED) {
            throw PaymentException.conflict("PAYMENT_NOT_REFUNDABLE", "Giao dịch chưa hoàn tất, không thể hoàn tiền", null);
        }
        if (payment.getMethod() == PaymentMethod.CASH) {
            throw PaymentException.conflict("PAYMENT_NOT_REFUNDABLE", "Hoàn tiền CASH chưa bật trong phạm vi Task 8", null);
        }

        long remaining = payment.getAmount() - payment.getRefundedAmount();
        long refundAmount = req.amount() == null ? remaining : req.amount();
        if (refundAmount <= 0 || refundAmount > remaining) {
            throw PaymentException.conflict(
                    "REFUND_EXCEEDS_AMOUNT",
                    "Số tiền hoàn vượt quá số tiền còn có thể hoàn",
                    Map.of("remainingRefundable", remaining, "requested", refundAmount)
            );
        }

        List<PaymentAllocation> allocations = allocationRepository.findByPaymentId(payment.getId());
        if (allocations.isEmpty()) {
            throw PaymentException.conflict("INVALID_PAYMENT_STATE", "Giao dịch không có phân bổ nguồn tiền", null);
        }
        PaymentAllocation realAlloc = allocations.stream()
                .filter(a -> a.getPocket() == Pocket.REAL).findFirst().orElse(null);
        PaymentAllocation demoAlloc = allocations.stream()
                .filter(a -> a.getPocket() == Pocket.DEMO).findFirst().orElse(null);

        long realRemaining = realAlloc == null ? 0 : realAlloc.getAmount() - realAlloc.getRefundedAmount();
        long demoRemaining = demoAlloc == null ? 0 : demoAlloc.getAmount() - demoAlloc.getRefundedAmount();

        // Hoàn đúng túi: ưu tiên trả lại tiền thật (REAL) trước, phần còn lại hoàn về DEMO.
        long realRefund = Math.min(realRemaining, refundAmount);
        long demoRefund = refundAmount - realRefund;
        if (demoRefund > demoRemaining) {
            throw PaymentException.conflict(
                    "REFUND_EXCEEDS_AMOUNT",
                    "Số tiền hoàn vượt quá phân bổ còn lại",
                    Map.of("realRemaining", realRemaining, "demoRemaining", demoRemaining)
            );
        }

        RefundDestination destination;
        if (realRefund > 0 && demoRefund > 0) {
            destination = RefundDestination.MIXED;
        } else if (realRefund > 0) {
            destination = RefundDestination.WALLET_REAL;
        } else {
            destination = RefundDestination.WALLET_DEMO;
        }

        // Khóa ví theo thứ tự walletId tăng dần để tránh deadlock khi có nhiều ví.
        Map<UUID, Wallet> lockedWallets = new HashMap<>();
        allocations.stream()
                .map(PaymentAllocation::getWalletId)
                .distinct()
                .sorted(Comparator.comparing(UUID::toString))
                .forEach(walletId -> lockedWallets.put(walletId, walletService.lockWalletById(walletId)));
        Wallet wallet = lockedWallets.get(allocations.get(0).getWalletId());

        Instant now = clock.instant();
        PaymentRefund refund = new PaymentRefund();
        refund.setPaymentId(payment.getId());
        refund.setIdempotencyKey(refundPaymentKey(key));
        refund.setAmount(refundAmount);
        refund.setRefundedRealAmount(realRefund);
        refund.setRefundedDemoAmount(demoRefund);
        refund.setReason(req.reason() == null ? RefundReason.ADMIN_ADJUST : req.reason());
        refund.setRefundDestination(destination);
        refund.setStatus("COMPLETED");
        refund.setRefundedBy(req.refundedBy());
        refund.setNote(req.note());
        refund.setCreatedAt(now);
        refund = refundRepository.saveAndFlush(refund);

        UUID entryGroupId = UUID.randomUUID();
        if (realRefund > 0) {
            realAlloc.setRefundedAmount(realAlloc.getRefundedAmount() + realRefund);
            allocationRepository.save(realAlloc);
            ledgerService.record(wallet, TransactionType.REAL_PAYMENT_REFUND, realRefund, entryGroupId,
                    payment.getId(), refund.getId(), null, req.refundedBy(), req.note());
        }
        if (demoRefund > 0) {
            demoAlloc.setRefundedAmount(demoAlloc.getRefundedAmount() + demoRefund);
            allocationRepository.save(demoAlloc);
            ledgerService.record(wallet, TransactionType.DEMO_CREDIT_REFUND, demoRefund, entryGroupId,
                    payment.getId(), refund.getId(), null, req.refundedBy(), req.note());
        }

        long totalRefunded = payment.getRefundedAmount() + refundAmount;
        payment.setRefundedAmount(totalRefunded);
        payment.setStatus(totalRefunded == payment.getAmount() ? PaymentStatus.REFUNDED : PaymentStatus.PARTIALLY_REFUNDED);
        paymentRepository.save(payment);

        outboxService.enqueue("PAYMENT", payment.getId(), "PAYMENT_REFUNDED", Map.of(
                "paymentId", payment.getId().toString(),
                "refundId", refund.getId().toString(),
                "amount", refundAmount,
                "refundedRealAmount", realRefund,
                "refundedDemoAmount", demoRefund,
                "refundDestination", destination.name(),
                "paymentStatus", payment.getStatus().name()
        ));
        meterRegistry.counter("payment_refund_total", "status", "COMPLETED").increment();

        return new RefundResponse(
                refund.getId(),
                payment.getId(),
                refundAmount,
                realRefund,
                demoRefund,
                destination.name(),
                payment.getStatus().name(),
                totalRefunded,
                key
        );
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPaymentForUser(UUID paymentId, UUID requesterId, String requesterRole) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> PaymentException.notFound("PAYMENT_NOT_FOUND", "Không tìm thấy giao dịch thanh toán"));
        if (!"ADMIN".equals(requesterRole) && !payment.getUserId().equals(requesterId)) {
            throw PaymentException.forbidden("FORBIDDEN", "Bạn không có quyền xem giao dịch này");
        }
        return toPaymentResponse(payment);
    }

    @Transactional(readOnly = true)
    public PaymentResponse getPaymentInternal(UUID paymentId) {
        Payment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> PaymentException.notFound("PAYMENT_NOT_FOUND", "Không tìm thấy giao dịch thanh toán"));
        return toPaymentResponse(payment);
    }

    private PaymentResponse toPaymentResponse(Payment payment) {
        List<AllocationResponse> allocations = allocationRepository.findByPaymentId(payment.getId()).stream()
                .map(a -> new AllocationResponse(a.getPocket().name(), a.getAmount(), a.getRefundedAmount()))
                .toList();
        List<PaymentRefundItem> refunds = refundRepository.findByPaymentIdOrderByCreatedAtDesc(payment.getId()).stream()
                .map(r -> new PaymentRefundItem(
                        r.getId(), r.getAmount(), r.getRefundedRealAmount(), r.getRefundedDemoAmount(),
                        r.getReason().name(), r.getRefundDestination().name(), r.getRefundedBy(), r.getNote(),
                        r.getCreatedAt()))
                .toList();
        return new PaymentResponse(
                payment.getId(),
                payment.getUserId(),
                payment.getOrderId(),
                payment.getOrderType() == null ? null : payment.getOrderType().name(),
                payment.getPurpose().name(),
                payment.getMethod().name(),
                payment.getAmount(),
                payment.getRefundedAmount(),
                payment.getStatus().name(),
                payment.getPaidAt(),
                payment.getCreatedAt(),
                allocations,
                refunds
        );
    }

    private ChargeResponse toChargeResponse(
            Payment payment,
            List<AllocationResponse> allocations,
            Long missingAmount,
            String key,
            VietQrResponse vietQr
    ) {
        return new ChargeResponse(
                payment.getId(),
                payment.getUserId(),
                payment.getOrderId(),
                payment.getOrderType() == null ? null : payment.getOrderType().name(),
                payment.getPurpose().name(),
                payment.getMethod().name(),
                payment.getAmount(),
                payment.getStatus().name(),
                payment.getPaidAt(),
                allocations,
                missingAmount,
                key,
                vietQr
        );
    }

    private PaymentAllocation saveAllocation(Payment payment, Wallet wallet, Pocket pocket, long amount) {
        PaymentAllocation allocation = new PaymentAllocation();
        allocation.setPaymentId(payment.getId());
        allocation.setWalletId(wallet.getId());
        allocation.setPocket(pocket);
        allocation.setAmount(amount);
        allocation.setRefundedAmount(0L);
        allocation.setCreatedAt(clock.instant());
        return allocationRepository.save(allocation);
    }

    private void validateOrderPayment(ChargeRequest request) {
        if (request.purpose() != PaymentPurpose.ORDER_PAYMENT) {
            throw PaymentException.badRequest("INVALID_CHARGE_REQUEST", "charge chỉ áp dụng cho ORDER_PAYMENT");
        }
        if (request.orderId() == null || request.orderType() == null) {
            throw PaymentException.badRequest("INVALID_CHARGE_REQUEST", "ORDER_PAYMENT phải có orderId và orderType");
        }
        if (request.amount() <= 0) {
            throw PaymentException.badRequest("INVALID_AMOUNT", "Số tiền phải lớn hơn 0");
        }
    }

    static String paymentIdempotencyKey(String scope, String key) {
        String tag = switch (scope) {
            case SCOPE_INTERNAL_CHARGE -> "chg";
            case SCOPE_PUBLIC_WALLET_PAY -> "pay";
            default -> "pmt";
        };
        String candidate = tag + ":" + key;
        return candidate.length() <= 120 ? candidate : IdempotencyService.sha256Hex(candidate);
    }

    static String refundPaymentKey(String key) {
        String candidate = "ref:" + key;
        return candidate.length() <= 120 ? candidate : IdempotencyService.sha256Hex(candidate);
    }
}
