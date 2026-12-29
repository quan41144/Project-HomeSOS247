package com.homesos247.payment.domain.enums;

public final class PaymentTypes {

    private PaymentTypes() {
    }

    public enum Pocket { REAL, DEMO }

    public enum Direction { CREDIT, DEBIT }

    public enum TransactionType {
        TOPUP_VIETQR,
        ADMIN_CREDIT,
        REAL_PAYMENT,
        REAL_PAYMENT_REFUND,
        DEMO_CREDIT,
        DEMO_CREDIT_REFUND,
        LATE_PAYMENT_REFUND,
        CASH_DISPUTE_REFUND
    }

    public enum CounterAccount {
        PROVIDER_CLEARING,
        SYSTEM_DEMO_GRANT,
        ORDER_REVENUE_CLEARING,
        DEMO_REVENUE_CLEARING,
        CASH_CLEARING
    }

    public enum PaymentPurpose { ORDER_PAYMENT, WALLET_TOPUP }

    public enum PaymentMethod { WALLET, VIETQR, CASH }

    public enum PaymentStatus { PENDING, COMPLETED, EXPIRED, CANCELLED, REFUNDED, PARTIALLY_REFUNDED }

    public enum OrderType { PURCHASE_ORDER, SERVICE_ORDER, DEBT_PAYMENT }

    public enum VietQrStatus { PENDING, PAID, EXPIRED, CANCELLED }

    public enum Provider { PAYOS, SEPAY }

    public enum TransferType { IN, OUT }

    public enum MatchStatus { MATCHED, UNMATCHED, LATE_REFUND }

    public enum UnmatchedReason {
        CODE_NOT_FOUND,
        AMOUNT_MISMATCH,
        LATE_PAYMENT_UNRESOLVED,
        ALREADY_PAID,
        INVALID_CONTENT
    }

    public enum UnmatchedStatus { PENDING, RESOLVED, IGNORED }

    public enum RefundReason {
        ORDER_CANCELLED,
        DELIVERY_FAILED,
        DISPUTE_FULL,
        DISPUTE_PARTIAL,
        ADMIN_ADJUST
    }

    public enum RefundDestination { WALLET_REAL, WALLET_DEMO, MIXED }

    public enum IdempotencyStatus { IN_PROGRESS, DONE }

    public enum OutboxStatus { PENDING, PUBLISHED, FAILED }

    public enum ReconciliationStatus { OK, MISMATCH }

    public enum TriggerSource { SCHEDULED, MANUAL }
}
