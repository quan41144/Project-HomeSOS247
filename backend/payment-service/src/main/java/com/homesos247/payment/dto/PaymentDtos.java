package com.homesos247.payment.dto;

import com.homesos247.payment.domain.enums.PaymentTypes.OrderType;
import com.homesos247.payment.domain.enums.PaymentTypes.PaymentMethod;
import com.homesos247.payment.domain.enums.PaymentTypes.PaymentPurpose;
import com.homesos247.payment.domain.enums.PaymentTypes.RefundReason;
import com.homesos247.payment.domain.enums.PaymentTypes.UnmatchedStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class PaymentDtos {

    private PaymentDtos() {
    }

    public record WalletResponse(
            UUID id,
            UUID userId,
            long realBalance,
            long demoBalance,
            long totalSpendable,
            Instant updatedAt
    ) {
    }

    public record WalletTransactionResponse(
            UUID id,
            String transactionType,
            String pocket,
            String direction,
            long amount,
            long balanceAfterReal,
            long balanceAfterDemo,
            UUID entryGroupId,
            String counterAccount,
            UUID paymentId,
            UUID paymentRefundId,
            UUID bankTransferId,
            UUID createdBy,
            String note,
            Instant createdAt
    ) {
    }

    public record AdminCreditRequest(
            @Min(value = 1, message = "Số tiền cộng demo phải lớn hơn 0")
            long amount,
            @NotBlank(message = "Lý do cộng demo không được để trống")
            @Size(max = 500, message = "Lý do tối đa 500 ký tự")
            String note
    ) {
    }

    public record AdminCreditResponse(
            UUID walletId,
            UUID userId,
            long realBalance,
            long demoBalance,
            UUID transactionId,
            UUID entryGroupId,
            String idempotencyKey
    ) {
    }

    public record GenerateVietQrRequest(
            @NotNull(message = "purpose không được để trống")
            PaymentPurpose purpose,
            @Min(value = 1, message = "Số tiền phải lớn hơn 0")
            long amount,
            UUID orderId,
            OrderType orderType,
            UUID targetOrderId
    ) {
    }

    public record VietQrResponse(
            UUID id,
            String paymentCode,
            String purpose,
            UUID userId,
            UUID paymentId,
            UUID targetOrderId,
            long amount,
            String status,
            Instant expiresAt,
            Instant paidAt,
            Instant createdAt,
            String bankCode,
            String accountNo,
            String accountName,
            String transferContent,
            String qrImageUrl
    ) {
    }

    public record ChargeRequest(
            @NotNull(message = "userId không được để trống")
            UUID userId,
            @NotNull(message = "purpose không được để trống")
            PaymentPurpose purpose,
            @NotNull(message = "method không được để trống")
            PaymentMethod method,
            @Min(value = 1, message = "Số tiền phải lớn hơn 0")
            long amount,
            UUID orderId,
            OrderType orderType,
            UUID targetOrderId,
            String note
    ) {
    }

    public record WalletPayRequest(
            @NotNull(message = "orderId không được để trống")
            UUID orderId,
            @NotNull(message = "orderType không được để trống")
            OrderType orderType,
            @Min(value = 1, message = "Số tiền phải lớn hơn 0")
            long amount,
            String note
    ) {
    }

    public record AllocationResponse(
            String pocket,
            long amount,
            long refundedAmount
    ) {
    }

    public record ChargeResponse(
            UUID paymentId,
            UUID userId,
            UUID orderId,
            String orderType,
            String purpose,
            String method,
            long amount,
            String status,
            Instant paidAt,
            List<AllocationResponse> allocations,
            Long missingAmount,
            String idempotencyKey,
            VietQrResponse vietQr
    ) {
    }

    public record RefundRequest(
            @NotNull(message = "paymentId không được để trống")
            UUID paymentId,
            @Min(value = 1, message = "Số tiền hoàn phải lớn hơn 0")
            Long amount,
            @NotNull(message = "reason không được để trống")
            RefundReason reason,
            UUID refundedBy,
            @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
            String note
    ) {
    }

    public record RefundResponse(
            UUID refundId,
            UUID paymentId,
            long amount,
            long refundedRealAmount,
            long refundedDemoAmount,
            String refundDestination,
            String paymentStatus,
            long paymentRefundedAmount,
            String idempotencyKey
    ) {
    }

    public record PaymentRefundItem(
            UUID id,
            long amount,
            long refundedRealAmount,
            long refundedDemoAmount,
            String reason,
            String refundDestination,
            UUID refundedBy,
            String note,
            Instant createdAt
    ) {
    }

    public record PaymentResponse(
            UUID paymentId,
            UUID userId,
            UUID orderId,
            String orderType,
            String purpose,
            String method,
            long amount,
            long refundedAmount,
            String status,
            Instant paidAt,
            Instant createdAt,
            List<AllocationResponse> allocations,
            List<PaymentRefundItem> refunds
    ) {
    }

    public record UnmatchedTransferResponse(
            UUID id,
            UUID bankTransferId,
            String provider,
            String providerTxId,
            long amount,
            String content,
            String reason,
            String status,
            String note,
            UUID resolvedBy,
            Instant resolvedAt,
            Instant createdAt
    ) {
    }

    public record ResolveUnmatchedRequest(
            @NotNull(message = "status không được để trống")
            UnmatchedStatus status,
            @Size(max = 500, message = "Ghi chú tối đa 500 ký tự")
            String note
    ) {
    }

    public record RevenueSummaryResponse(
            Instant from,
            Instant to,
            String timezone,
            long realRevenue,
            long realPaymentGross,
            long realPaymentRefund,
            long demoOrderValue,
            long demoCreditGross,
            long demoCreditRefund,
            long netTopup,
            long latePaymentRefundTotal,
            long adminCreditTotal,
            long cashReconciledRevenue,
            long unmatchedPendingCount
    ) {
    }

    public record DailyRevenueResponse(
            String date,
            long realRevenue,
            long demoOrderValue
    ) {
    }

    public record WebhookResponse(
            boolean accepted,
            boolean duplicate,
            String status,
            String matchStatus,
            String message,
            UUID bankTransferId,
            UUID paymentId,
            String reason
    ) {
    }

    public record SimulateWebhookRequest(
            @NotBlank(message = "provider không được để trống")
            String provider,
            @NotBlank(message = "providerTxId không được để trống")
            String providerTxId,
            @Min(value = 1, message = "Số tiền phải lớn hơn 0")
            long amount,
            String content,
            String accountNumber,
            String transferType,
            Instant transferTime,
            String eventKey
    ) {
    }

    public record WalletMismatch(
            UUID walletId,
            UUID userId,
            String pocket,
            long walletBalance,
            long ledgerBalance,
            long difference
    ) {
    }

    public record ReconciliationResponse(
            UUID runId,
            String status,
            int walletsChecked,
            int mismatchesCount,
            List<WalletMismatch> mismatches,
            Instant createdAt
    ) {
    }

    public record OutboxEventResponse(
            UUID id,
            String aggregateType,
            UUID aggregateId,
            String eventType,
            String payload,
            String status,
            int retryCount,
            Instant createdAt,
            Instant publishedAt
    ) {
    }

    public record BankTransferResponse(
            UUID id,
            String provider,
            String providerTxId,
            String transferType,
            long amount,
            String content,
            String accountNumber,
            Instant transferTime,
            String matchStatus,
            UUID matchedVietqrCodeId,
            UUID matchedPaymentId,
            Instant processedAt,
            Instant createdAt,
            String rawPayload
    ) {
    }

    public record WebhookEventResponse(
            UUID id,
            String provider,
            String eventKey,
            String providerTxId,
            String eventType,
            boolean signatureValid,
            UUID bankTransferId,
            Instant receivedAt,
            String rawPayload
    ) {
    }
}
