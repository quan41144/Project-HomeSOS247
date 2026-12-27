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
import java.util.ArrayList;
import java.util.Collection;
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
                .findByRetentionExpiresAtBeforeAndSelfiePhotoUrlNotIn(
                        Instant.now(),
                        List.of(ShiftCheckin.PURGED_URL_SENTINEL, ShiftCheckin.PURGED_ANONYMIZED_SENTINEL));

        List<ShiftCheckin> updated = new ArrayList<>();
        int failed = 0;
        for (ShiftCheckin c : expired) {
            // Chỉ đánh dấu PURGED khi storage xóa thành công; nếu Cloudinary/đĩa lỗi tạm thời
            // thì giữ nguyên URL để lần chạy sau thử xóa lại (tránh bỏ sót ảnh quá hạn 90 ngày).
            if (selfiePhotoStorage.deleteByRelativeUrl(c.getSelfiePhotoUrl())) {
                c.setSelfiePhotoUrl(ShiftCheckin.PURGED_URL_SENTINEL);
                updated.add(c);
            } else {
                failed++;
            }
        }
        if (!updated.isEmpty()) {
            checkinRepository.saveAll(updated);
            log.info("Purged {} expired check-in selfie photo(s) past 90-day retention", updated.size());
        }
        if (failed > 0) {
            log.warn("Could not delete {} expired check-in selfie photo(s); will retry on next run", failed);
        }
    }
}
