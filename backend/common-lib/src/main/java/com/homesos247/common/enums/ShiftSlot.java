package com.homesos247.common.enums;

import java.time.LocalTime;

public enum ShiftSlot {
    MORNING(LocalTime.of(6, 0), LocalTime.of(11, 0)),
    NOON(LocalTime.of(11, 0), LocalTime.of(14, 0)),
    AFTERNOON(LocalTime.of(14, 0), LocalTime.of(18, 0)),
    EVENING(LocalTime.of(18, 0), LocalTime.of(22, 0)),
    NIGHT(LocalTime.of(22, 0), LocalTime.of(6, 0));

    private final LocalTime startTime;
    private final LocalTime endTime;

    ShiftSlot(LocalTime startTime, LocalTime endTime) {
        this.startTime = startTime;
        this.endTime = endTime;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }
}
