package com.homesos247.common.util;

import com.homesos247.common.enums.ShiftSlot;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class TimeSlotUtilsTest {

    @Test
    void nightShiftCrossesMidnightInVietnamTime() {
        LocalDate date = LocalDate.of(2026, 12, 23);
        var window = TimeSlotUtils.toUtcWindow(date, ShiftSlot.NIGHT);

        var expectedStart = ZonedDateTime.of(2026, 12, 23, 22, 0, 0, 0, TimeSlotUtils.VN_ZONE).toInstant();
        var expectedEnd = ZonedDateTime.of(2026, 12, 24, 6, 0, 0, 0, TimeSlotUtils.VN_ZONE).toInstant();

        assertEquals(expectedStart, window.start());
        assertEquals(expectedEnd, window.end());
    }

    @Test
    void morningShiftConvertsToPreviousUtcDay() {
        LocalDate date = LocalDate.of(2026, 12, 23);
        var window = TimeSlotUtils.toUtcWindow(date, ShiftSlot.MORNING);

        // 06:00 UTC+7 ngày 23/12 = 23:00Z ngày 22/12
        assertEquals(Instant.parse("2026-12-22T23:00:00Z"), window.start());
        assertEquals(Instant.parse("2026-12-23T04:00:00Z"), window.end());
    }

    @Test
    void allDaySlotsAreContiguousAcrossMidnight() {
        LocalDate date = LocalDate.of(2026, 12, 23);
        List<TimeSlotUtils.TimeWindow> windows = List.of(
                TimeSlotUtils.toUtcWindow(date, ShiftSlot.MORNING),
                TimeSlotUtils.toUtcWindow(date, ShiftSlot.NOON),
                TimeSlotUtils.toUtcWindow(date, ShiftSlot.AFTERNOON),
                TimeSlotUtils.toUtcWindow(date, ShiftSlot.EVENING),
                TimeSlotUtils.toUtcWindow(date, ShiftSlot.NIGHT)
        );
        for (int i = 1; i < windows.size(); i++) {
            assertEquals(windows.get(i - 1).end(), windows.get(i).start());
        }
        assertEquals(windows.get(3).end(), windows.get(4).start());
        assertEquals(windows.get(0).start().plusSeconds(24 * 3600), windows.get(4).end());
        assertEquals(24 * 3600, windows.stream()
                .mapToLong(w -> w.end().getEpochSecond() - w.start().getEpochSecond()).sum());
    }

    @Test
    void shiftChainCoversContinuousSlotsButRejectsGap() {
        LocalDate date = LocalDate.of(2026, 12, 23);
        var morning = TimeSlotUtils.toUtcWindow(date, ShiftSlot.MORNING);
        var noon = TimeSlotUtils.toUtcWindow(date, ShiftSlot.NOON);
        var afternoon = TimeSlotUtils.toUtcWindow(date, ShiftSlot.AFTERNOON);

        var reqStart = ZonedDateTime.of(2026, 12, 23, 10, 0, 0, 0, TimeSlotUtils.VN_ZONE).toInstant();
        var reqEnd = ZonedDateTime.of(2026, 12, 23, 12, 30, 0, 0, TimeSlotUtils.VN_ZONE).toInstant();

        assertTrue(TimeSlotUtils.isCoveredByShiftChain(List.of(noon, morning), reqStart, reqEnd));
        assertFalse(TimeSlotUtils.isCoveredByShiftChain(List.of(morning, afternoon), reqStart, reqEnd));
    }

    @Test
    void shiftChainCoversAcrossMidnightWithEveningAndNight() {
        LocalDate date = LocalDate.of(2026, 12, 23);
        var evening = TimeSlotUtils.toUtcWindow(date, ShiftSlot.EVENING);
        var night = TimeSlotUtils.toUtcWindow(date, ShiftSlot.NIGHT);
        var reqStart = ZonedDateTime.of(2026, 12, 23, 21, 0, 0, 0, TimeSlotUtils.VN_ZONE).toInstant();
        var reqEnd = ZonedDateTime.of(2026, 12, 24, 5, 0, 0, 0, TimeSlotUtils.VN_ZONE).toInstant();

        assertTrue(TimeSlotUtils.isCoveredByShiftChain(List.of(night, evening), reqStart, reqEnd));
    }

    @Test
    void shiftChainRejectsEmptyInvalidRangeAndPartialCoverage() {
        var w = TimeSlotUtils.toUtcWindow(LocalDate.of(2026, 12, 23), ShiftSlot.MORNING);
        assertFalse(TimeSlotUtils.isCoveredByShiftChain(null, w.start(), w.end()));
        assertFalse(TimeSlotUtils.isCoveredByShiftChain(List.of(), w.start(), w.end()));
        assertFalse(TimeSlotUtils.isCoveredByShiftChain(List.of(w), w.end(), w.start()));
        assertFalse(TimeSlotUtils.isCoveredByShiftChain(List.of(w), w.start(), w.end().plusSeconds(1)));
        assertFalse(TimeSlotUtils.isCoveredByShiftChain(List.of(w), w.start().minusSeconds(1), w.end()));
    }

    @Test
    void overlapsUsesHalfOpenIntervals() {
        Instant t0 = Instant.parse("2026-12-23T00:00:00Z");
        Instant t1 = t0.plusSeconds(3600);
        Instant t2 = t1.plusSeconds(3600);
        assertTrue(TimeSlotUtils.overlaps(t0, t2, t1, t2.plusSeconds(60)));
        assertFalse(TimeSlotUtils.overlaps(t0, t1, t1, t2));
    }

    @Test
    void timeWindowRejectsNonPositiveDuration() {
        Instant t0 = Instant.parse("2026-12-23T00:00:00Z");
        assertThrows(IllegalArgumentException.class, () -> new TimeSlotUtils.TimeWindow(t0, t0));
        assertThrows(IllegalArgumentException.class, () -> new TimeSlotUtils.TimeWindow(t0, t0.minusSeconds(1)));
    }
}
