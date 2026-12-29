package com.homesos247.payment.service;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import com.homesos247.payment.domain.entity.ReconciliationRun;
import com.homesos247.payment.domain.entity.Wallet;
import com.homesos247.payment.domain.enums.PaymentTypes.ReconciliationStatus;
import com.homesos247.payment.domain.enums.PaymentTypes.TriggerSource;
import com.homesos247.payment.dto.PaymentDtos.ReconciliationResponse;
import com.homesos247.payment.dto.PaymentDtos.WalletMismatch;
import com.homesos247.payment.repository.ReconciliationRunRepository;
import com.homesos247.payment.repository.WalletRepository;
import com.homesos247.payment.repository.WalletTransactionRepository;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Đối soát định kỳ: số dư lưu trên wallets phải bằng tổng sổ cái theo từng túi,
 * và tổng payment_allocations của mỗi payment phải bằng payments.amount.
 */
@Service
public class ReconciliationService {

    private static final Logger log = LoggerFactory.getLogger(ReconciliationService.class);

    private final WalletRepository walletRepository;
    private final WalletTransactionRepository transactionRepository;
    private final ReconciliationRunRepository runRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final MeterRegistry meterRegistry;

    public ReconciliationService(
            WalletRepository walletRepository,
            WalletTransactionRepository transactionRepository,
            ReconciliationRunRepository runRepository,
            ObjectMapper objectMapper,
            Clock clock,
            MeterRegistry meterRegistry
    ) {
        this.walletRepository = walletRepository;
        this.transactionRepository = transactionRepository;
        this.runRepository = runRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
        this.meterRegistry = meterRegistry;
    }

    @Scheduled(cron = "${app.payment.reconciliation.cron:0 0 2 * * *}")
    public void scheduledRun() {
        try {
            run(null, TriggerSource.SCHEDULED);
        } catch (RuntimeException ex) {
            log.error("Đối soát sổ cái định kỳ thất bại: {}", ex.getMessage(), ex);
        }
    }

    @Transactional
    public ReconciliationResponse run(UUID triggeredBy, TriggerSource source) {
        Map<String, Long> ledgerBalances = new HashMap<>();
        for (Object[] row : transactionRepository.sumLedgerBalancesGrouped()) {
            String key = row[0] + ":" + row[1];
            ledgerBalances.put(key, ((Number) row[2]).longValue());
        }

        List<Wallet> wallets = walletRepository.findAll();
        List<WalletMismatch> mismatches = new ArrayList<>();
        for (Wallet wallet : wallets) {
            long ledgerReal = ledgerBalances.getOrDefault(wallet.getId() + ":REAL", 0L);
            long ledgerDemo = ledgerBalances.getOrDefault(wallet.getId() + ":DEMO", 0L);
            if (ledgerReal != wallet.getRealBalance()) {
                mismatches.add(new WalletMismatch(
                        wallet.getId(), wallet.getUserId(), "REAL",
                        wallet.getRealBalance(), ledgerReal, wallet.getRealBalance() - ledgerReal));
            }
            if (ledgerDemo != wallet.getDemoBalance()) {
                mismatches.add(new WalletMismatch(
                        wallet.getId(), wallet.getUserId(), "DEMO",
                        wallet.getDemoBalance(), ledgerDemo, wallet.getDemoBalance() - ledgerDemo));
            }
        }

        List<UUID> allocationMismatches = transactionRepository.findPaymentsWithAllocationMismatch();
        ReconciliationStatus status = (mismatches.isEmpty() && allocationMismatches.isEmpty())
                ? ReconciliationStatus.OK : ReconciliationStatus.MISMATCH;

        Map<String, Object> details = new HashMap<>();
        details.put("walletMismatches", mismatches);
        details.put("allocationMismatchPaymentIds", allocationMismatches);

        ReconciliationRun run = new ReconciliationRun();
        run.setTriggeredBy(triggeredBy);
        run.setTriggerSource(source == null ? TriggerSource.SCHEDULED : source);
        run.setWalletsChecked(wallets.size());
        run.setMismatchesCount(mismatches.size() + allocationMismatches.size());
        run.setStatus(status);
        run.setDetails(toJson(details));
        run.setCreatedAt(clock.instant());
        runRepository.save(run);

        meterRegistry.counter("payment_reconciliation_mismatches_total").increment(run.getMismatchesCount());
        if (status == ReconciliationStatus.MISMATCH) {
            log.error("Đối soát phát hiện {} sai lệch: wallets={} allocations={}",
                    run.getMismatchesCount(), mismatches.size(), allocationMismatches.size());
        } else {
            log.info("Đối soát OK: {} ví khớp sổ cái", wallets.size());
        }
        return new ReconciliationResponse(
                run.getId(), run.getStatus().name(), run.getWalletsChecked(), run.getMismatchesCount(),
                mismatches, run.getCreatedAt());
    }

    @Transactional(readOnly = true)
    public List<ReconciliationRun> recentRuns() {
        return runRepository.findTop20ByOrderByCreatedAtDesc();
    }

    private String toJson(Map<String, Object> details) {
        try {
            return objectMapper.writeValueAsString(details);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Không thể serialize kết quả đối soát", ex);
        }
    }
}
