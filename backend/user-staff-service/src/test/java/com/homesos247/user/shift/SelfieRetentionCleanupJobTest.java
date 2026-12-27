package com.homesos247.user.shift;

import com.homesos247.user.shift.entity.ShiftCheckin;
import com.homesos247.user.shift.job.SelfieRetentionCleanupJob;
import com.homesos247.user.shift.repository.ShiftCheckinRepository;
import com.homesos247.user.shift.service.SelfiePhotoStorage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SelfieRetentionCleanupJobTest {

    @Mock
    private ShiftCheckinRepository checkinRepository;
    @Mock
    private SelfiePhotoStorage selfiePhotoStorage;

    @Test
    void onlyMarksPurgedWhenStorageDeletionSucceeds_andRetriesFailuresLater() {
        ShiftCheckin ok = ShiftCheckin.builder()
                .id(UUID.randomUUID())
                .selfiePhotoUrl("/uploads/checkins/ok.jpg")
                .retentionExpiresAt(Instant.now().minusSeconds(3600))
                .build();
        ShiftCheckin failing = ShiftCheckin.builder()
                .id(UUID.randomUUID())
                .selfiePhotoUrl("https://res.cloudinary.com/demo/image/upload/v1/homesos247/checkins/fail.jpg")
                .retentionExpiresAt(Instant.now().minusSeconds(3600))
                .build();
        String failedUrl = failing.getSelfiePhotoUrl();

        when(checkinRepository.findByRetentionExpiresAtBeforeAndSelfiePhotoUrlNotIn(any(), anyCollection()))
                .thenReturn(List.of(ok, failing));
        when(selfiePhotoStorage.deleteByRelativeUrl("/uploads/checkins/ok.jpg")).thenReturn(true);
        when(selfiePhotoStorage.deleteByRelativeUrl(failedUrl)).thenReturn(false);

        SelfieRetentionCleanupJob job = new SelfieRetentionCleanupJob(checkinRepository, selfiePhotoStorage);
        job.purgeExpiredSelfies();

        assertEquals(ShiftCheckin.PURGED_URL_SENTINEL, ok.getSelfiePhotoUrl());
        assertEquals(failedUrl, failing.getSelfiePhotoUrl());

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ShiftCheckin>> captor = ArgumentCaptor.forClass(List.class);
        verify(checkinRepository).saveAll(captor.capture());
        assertEquals(List.of(ok), captor.getValue());
    }
}
