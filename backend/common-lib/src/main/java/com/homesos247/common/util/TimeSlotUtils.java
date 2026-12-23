package com.homesos247.common.util;

import com.homesos247.common.enums.ShiftSlot;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.List;

public final class TimeSlotUtils {
    public static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private TimeSlotUtils() {}

    public record TimeWindow(Instant start, Instant end) {
        public TimeWindow {
            if (!end.isAfter(start)) {
                throw new IllegalArgumentException("end must be after start");
            }
        }
    }

    public static TimeWindow toUtcWindow(LocalDate shiftDate, ShiftSlot slot) {
        ZonedDateTime startZdt = ZonedDateTime.of(shiftDate, slot.getStartTime(), VN_ZONE);
        LocalDate endDate = !slot.getEndTime().isAfter(slot.getStartTime())
                ? shiftDate.plusDays(1)
                : shiftDate;
        ZonedDateTime endZdt = ZonedDateTime.of(endDate, slot.getEndTime(), VN_ZONE);
        return new TimeWindow(startZdt.toInstant(), endZdt.toInstant());
    }

    public static boolean overlaps(Instant aStart, Instant aEnd, Instant bStart, Instant bEnd) {
        return aStart.isBefore(bEnd) && bStart.isBefore(aEnd);
    }

    public static boolean isCoveredByShiftChain(List<TimeWindow> shifts, Instant requiredStart, Instant requiredEnd) {
        if (shifts == null || shifts.isEmpty() || !requiredEnd.isAfter(requiredStart)) {
            return false;
        }
        List<TimeWindow> sorted = shifts.stream()
                .sorted(Comparator.comparing(TimeWindow::start))
                .toList();

        Instant mergedStart = sorted.get(0).start();
        Instant mergedEnd = sorted.get(0).end();

        for (int i = 1; i < sorted.size(); i++) {
            TimeWindow next = sorted.get(i);
            if (!next.start().isAfter(mergedEnd)) {
                if (next.end().isAfter(mergedEnd)) {
                    mergedEnd = next.end();
                }
            } else {
                if (!mergedStart.isAfter(requiredStart) && !mergedEnd.isBefore(requiredEnd)) {
                    return true;
                }
                mergedStart = next.start();
                mergedEnd = next.end();
            }
        }
        return !mergedStart.isAfter(requiredStart) && !mergedEnd.isBefore(requiredEnd);
    }
}
