package com.homesos247.payment.service;

import com.homesos247.payment.config.PaymentProperties;
import com.homesos247.payment.domain.enums.PaymentTypes.Direction;
import com.homesos247.payment.domain.enums.PaymentTypes.PaymentMethod;
import com.homesos247.payment.domain.enums.PaymentTypes.PaymentStatus;
import com.homesos247.payment.domain.enums.PaymentTypes.TransactionType;
import com.homesos247.payment.domain.enums.PaymentTypes.UnmatchedStatus;
import com.homesos247.payment.dto.PaymentDtos.DailyRevenueResponse;
import com.homesos247.payment.dto.PaymentDtos.RevenueSummaryResponse;
import com.homesos247.payment.exception.PaymentException;
import com.homesos247.payment.repository.PaymentRepository;
import com.homesos247.payment.repository.UnmatchedBankTransferRepository;
import com.homesos247.payment.repository.WalletTransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Service
public class RevenueService {

    private static final Set<PaymentStatus> CASH_REVENUE_STATUSES =
            EnumSet.of(PaymentStatus.COMPLETED, PaymentStatus.REFUNDED, PaymentStatus.PARTIALLY_REFUNDED);

    private final WalletTransactionRepository transactionRepository;
    private final PaymentRepository paymentRepository;
    private final UnmatchedBankTransferRepository unmatchedRepository;
    private final PaymentProperties properties;
    private final Clock clock;

    public RevenueService(
            WalletTransactionRepository transactionRepository,
            PaymentRepository paymentRepository,
            UnmatchedBankTransferRepository unmatchedRepository,
            PaymentProperties properties,
            Clock clock
    ) {
        this.transactionRepository = transactionRepository;
        this.paymentRepository = paymentRepository;
        this.unmatchedRepository = unmatchedRepository;
        this.properties = properties;
        this.clock = clock;
    }

    public record TimeRange(Instant from, Instant to, ZoneId zone) {
    }

    public TimeRange parseRange(String fromParam, String toParam) {
        ZoneId zone = ZoneId.of(properties.getRevenue().getTimezone());
        Instant now = clock.instant();
        Instant from;
        Instant to;
        if (fromParam == null || fromParam.isBlank()) {
            from = LocalDate.now(zone).atStartOfDay(zone).toInstant();
        } else {
            from = parseStart(fromParam.trim(), zone);
        }
        if (toParam == null || toParam.isBlank()) {
            to = now;
        } else {
            to = parseEnd(toParam.trim(), zone);
        }
        if (!from.isBefore(to)) {
            throw PaymentException.badRequest("INVALID_TIME_RANGE", "Thời gian bắt đầu phải nhỏ hơn thời gian kết thúc");
        }
        return new TimeRange(from, to, zone);
    }

    @Transactional(readOnly = true)
    public RevenueSummaryResponse summary(String fromParam, String toParam) {
        TimeRange range = parseRange(fromParam, toParam);
        Instant from = range.from();
        Instant to = range.to();

        long realPaymentGross = transactionRepository.sumByTypeAndDirectionInRange(
                TransactionType.REAL_PAYMENT, Direction.DEBIT, from, to);
        long realPaymentRefund = transactionRepository.sumByTypeAndDirectionInRange(
                TransactionType.REAL_PAYMENT_REFUND, Direction.CREDIT, from, to);
        long demoCreditGross = transactionRepository.sumByTypeAndDirectionInRange(
                TransactionType.DEMO_CREDIT, Direction.DEBIT, from, to);
        long demoCreditRefund = transactionRepository.sumByTypeAndDirectionInRange(
                TransactionType.DEMO_CREDIT_REFUND, Direction.CREDIT, from, to);
        long netTopup = transactionRepository.sumByTypeAndDirectionInRange(
                TransactionType.TOPUP_VIETQR, Direction.CREDIT, from, to);
        long latePaymentRefundTotal = transactionRepository.sumByTypeAndDirectionInRange(
                TransactionType.LATE_PAYMENT_REFUND, Direction.CREDIT, from, to);
        long adminCreditTotal = transactionRepository.sumByTypeAndDirectionInRange(
                TransactionType.ADMIN_CREDIT, Direction.CREDIT, from, to);
        long cashReconciledRevenue = paymentRepository.sumCashReconciledAmount(
                PaymentMethod.CASH, CASH_REVENUE_STATUSES, from, to);
        long unmatchedPending = unmatchedRepository.countByStatus(UnmatchedStatus.PENDING);

        return new RevenueSummaryResponse(
                from,
                to,
                range.zone().getId(),
                realPaymentGross - realPaymentRefund,
                realPaymentGross,
                realPaymentRefund,
                demoCreditGross - demoCreditRefund,
                demoCreditGross,
                demoCreditRefund,
                netTopup,
                latePaymentRefundTotal,
                adminCreditTotal,
                cashReconciledRevenue,
                unmatchedPending
        );
    }

    @Transactional(readOnly = true)
    public List<DailyRevenueResponse> daily(String fromParam, String toParam) {
        TimeRange range = parseRange(fromParam, toParam);
        List<Object[]> rows = transactionRepository.dailyRevenue(range.from(), range.to(), range.zone().getId());
        return rows.stream()
                .map(row -> new DailyRevenueResponse(
                        String.valueOf(row[0]),
                        ((Number) row[1]).longValue(),
                        ((Number) row[2]).longValue()))
                .toList();
    }

    private Instant parseStart(String raw, ZoneId zone) {
        if (raw.length() == 10) {
            try {
                return LocalDate.parse(raw).atStartOfDay(zone).toInstant();
            } catch (DateTimeParseException ex) {
                throw PaymentException.badRequest("INVALID_DATE", "Ngày không hợp lệ: " + raw);
            }
        }
        return parseInstant(raw);
    }

    private Instant parseEnd(String raw, ZoneId zone) {
        if (raw.length() == 10) {
            try {
                return LocalDate.parse(raw).plusDays(1).atStartOfDay(zone).toInstant();
            } catch (DateTimeParseException ex) {
                throw PaymentException.badRequest("INVALID_DATE", "Ngày không hợp lệ: " + raw);
            }
        }
        return parseInstant(raw);
    }

    private Instant parseInstant(String raw) {
        try {
            return OffsetDateTime.parse(raw).toInstant();
        } catch (DateTimeParseException ignored) {
            try {
                return Instant.parse(raw);
            } catch (DateTimeParseException ex) {
                throw PaymentException.badRequest("INVALID_DATE", "Thời gian không hợp lệ (cần ISO-8601): " + raw);
            }
        }
    }
}
