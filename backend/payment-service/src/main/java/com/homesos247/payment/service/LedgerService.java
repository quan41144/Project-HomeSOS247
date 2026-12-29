package com.homesos247.payment.service;

import com.homesos247.payment.domain.entity.Wallet;
import com.homesos247.payment.domain.entity.WalletTransaction;
import com.homesos247.payment.domain.enums.PaymentTypes.CounterAccount;
import com.homesos247.payment.domain.enums.PaymentTypes.Direction;
import com.homesos247.payment.domain.enums.PaymentTypes.Pocket;
import com.homesos247.payment.domain.enums.PaymentTypes.TransactionType;
import com.homesos247.payment.exception.PaymentException;
import com.homesos247.payment.repository.WalletRepository;
import com.homesos247.payment.repository.WalletTransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

/**
 * Ghi sổ cái append-only trong transaction hiện tại. Caller phải đã khóa row ví bằng SELECT ... FOR UPDATE.
 */
@Service
public class LedgerService {

    private final WalletTransactionRepository transactionRepository;
    private final WalletRepository walletRepository;
    private final Clock clock;

    public LedgerService(
            WalletTransactionRepository transactionRepository,
            WalletRepository walletRepository,
            Clock clock
    ) {
        this.transactionRepository = transactionRepository;
        this.walletRepository = walletRepository;
        this.clock = clock;
    }

    public WalletTransaction record(
            Wallet wallet,
            TransactionType type,
            long amount,
            UUID entryGroupId,
            UUID paymentId,
            UUID paymentRefundId,
            UUID bankTransferId,
            UUID createdBy,
            String note
    ) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Ledger amount must be > 0");
        }
        LedgerRule rule = ruleOf(type);
        long balanceReal = wallet.getRealBalance();
        long balanceDemo = wallet.getDemoBalance();

        if (rule.pocket() == Pocket.REAL) {
            if (rule.direction() == Direction.DEBIT) {
                if (balanceReal < amount) {
                    throw PaymentException.conflict(
                            "INSUFFICIENT_BALANCE",
                            "Số dư túi thật không đủ",
                            java.util.Map.of("missingAmount", amount - balanceReal)
                    );
                }
                balanceReal -= amount;
            } else {
                balanceReal = Math.addExact(balanceReal, amount);
            }
        } else {
            if (rule.direction() == Direction.DEBIT) {
                if (balanceDemo < amount) {
                    throw PaymentException.conflict(
                            "INSUFFICIENT_BALANCE",
                            "Số dư túi demo không đủ",
                            java.util.Map.of("missingAmount", amount - balanceDemo)
                    );
                }
                balanceDemo -= amount;
            } else {
                balanceDemo = Math.addExact(balanceDemo, amount);
            }
        }

        wallet.setRealBalance(balanceReal);
        wallet.setDemoBalance(balanceDemo);
        walletRepository.save(wallet);

        WalletTransaction tx = new WalletTransaction();
        tx.setWalletId(wallet.getId());
        tx.setUserId(wallet.getUserId());
        tx.setTransactionType(type);
        tx.setPocket(rule.pocket());
        tx.setDirection(rule.direction());
        tx.setAmount(amount);
        tx.setBalanceAfterReal(balanceReal);
        tx.setBalanceAfterDemo(balanceDemo);
        tx.setEntryGroupId(entryGroupId == null ? UUID.randomUUID() : entryGroupId);
        tx.setCounterAccount(rule.counterAccount());
        tx.setPaymentId(paymentId);
        tx.setPaymentRefundId(paymentRefundId);
        tx.setBankTransferId(bankTransferId);
        tx.setCreatedBy(createdBy);
        tx.setNote(note);
        tx.setCreatedAt(clock.instant());
        return transactionRepository.save(tx);
    }

    public static LedgerRule ruleOf(TransactionType type) {
        return switch (type) {
            case TOPUP_VIETQR -> new LedgerRule(Pocket.REAL, Direction.CREDIT, CounterAccount.PROVIDER_CLEARING);
            case ADMIN_CREDIT -> new LedgerRule(Pocket.DEMO, Direction.CREDIT, CounterAccount.SYSTEM_DEMO_GRANT);
            case REAL_PAYMENT -> new LedgerRule(Pocket.REAL, Direction.DEBIT, CounterAccount.ORDER_REVENUE_CLEARING);
            case REAL_PAYMENT_REFUND -> new LedgerRule(Pocket.REAL, Direction.CREDIT, CounterAccount.ORDER_REVENUE_CLEARING);
            case DEMO_CREDIT -> new LedgerRule(Pocket.DEMO, Direction.DEBIT, CounterAccount.DEMO_REVENUE_CLEARING);
            case DEMO_CREDIT_REFUND -> new LedgerRule(Pocket.DEMO, Direction.CREDIT, CounterAccount.DEMO_REVENUE_CLEARING);
            case LATE_PAYMENT_REFUND -> new LedgerRule(Pocket.REAL, Direction.CREDIT, CounterAccount.PROVIDER_CLEARING);
            case CASH_DISPUTE_REFUND -> new LedgerRule(Pocket.REAL, Direction.CREDIT, CounterAccount.CASH_CLEARING);
        };
    }

    public record LedgerRule(Pocket pocket, Direction direction, CounterAccount counterAccount) {
    }
}
