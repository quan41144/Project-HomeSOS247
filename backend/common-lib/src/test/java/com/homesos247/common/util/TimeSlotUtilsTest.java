package com.homesos247.common.util;

import com.homesos247.common.enums.ShiftSlot;
import org.junit.jupiter.api.Test;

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
}
