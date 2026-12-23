package com.homesos247.user.shift.job;

import com.homesos247.user.shift.entity.ShiftCheckin;
import com.homesos247.user.shift.repository.ShiftCheckinRepository;
import com.homesos247.user.shift.service.SelfiePhotoStorage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class SelfieRetentionCleanupJob {

    private final ShiftCheckinRepository checkinRepository;
    private final SelfiePhotoStorage selfiePhotoStorage;

    @Scheduled(cron = "${app.storage.selfie-cleanup-cron:0 30 3 * * *}")
    @Transactional
    public void purgeExpiredSelfies() {
        List<ShiftCheckin> expired = checkinRepository
                .findByRetentionExpiresAtBeforeAndSelfiePhotoUrlNot(
                        Instant.now(), ShiftCheckin.PURGED_URL_SENTINEL);

        for (ShiftCheckin c : expired) {
            selfiePhotoStorage.deleteByRelativeUrl(c.getSelfiePhotoUrl());
            c.setSelfiePhotoUrl(ShiftCheckin.PURGED_URL_SENTINEL);
        }
        if (!expired.isEmpty()) {
            checkinRepository.saveAll(expired);
            log.info("Purged {} expired check-in selfie photo(s) past 90-day retention", expired.size());
        }
    }
}
