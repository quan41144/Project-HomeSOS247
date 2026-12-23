package com.homesos247.user.staff.job;

import com.homesos247.user.staff.service.CccdTempPhotoStorage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Slf4j
@Component
public class CccdTempCleanupJob {

    private final CccdTempPhotoStorage tempPhotoStorage;
    private final Duration retention;

    public CccdTempCleanupJob(
            CccdTempPhotoStorage tempPhotoStorage,
            @Value("${app.storage.cccd-temp-retention-days:7}") long retentionDays) {
        this.tempPhotoStorage = tempPhotoStorage;
        this.retention = Duration.ofDays(retentionDays);
    }

    @Scheduled(cron = "${app.storage.cccd-cleanup-cron:0 0 * * * *}")
    public void cleanupExpiredCccdPhotos() {
        int removed = tempPhotoStorage.purgeExpired(retention);
        if (removed > 0) {
            log.info("CCCD temp cleanup purged {} expired encrypted file(s)", removed);
        }
    }
}
