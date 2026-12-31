package com.homesos247.payment.config;

import com.homesos247.payment.domain.enums.PaymentTypes.UnmatchedStatus;
import com.homesos247.payment.repository.UnmatchedBankTransferRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class PaymentMetricsConfig {

    /** Gauge số giao dịch chưa khớp đang PENDING — dùng cho Prometheus alert (vd > 0 kéo dài). */
    @Bean
    public Gauge unmatchedPendingGauge(
            UnmatchedBankTransferRepository unmatchedRepository,
            MeterRegistry meterRegistry
    ) {
        return Gauge.builder("payment_unmatched_pending",
                        unmatchedRepository,
                        repo -> repo.countByStatus(UnmatchedStatus.PENDING))
                .description("Số giao dịch ngân hàng chưa khớp đang ở trạng thái PENDING")
                .register(meterRegistry);
    }
}
