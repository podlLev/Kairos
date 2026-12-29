package com.kairos.scheduling;

import com.kairos.availability.TimeInterval;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;

/** Helpers for comparing a slot with local clock times of a time zone. */
public final class SlotMath {

    private SlotMath() {
    }

    /**
     * The fraction (0 to 1) of the slot that lies within [from, to) of the local day(s) it touches,
     * as seen in {@code zone}.
     */
    public static double overlapFraction(TimeInterval slot, ZoneId zone, LocalTime from, LocalTime to) {
        LocalDate firstDay = slot.start().atZone(zone).toLocalDate();
        LocalDate lastDay = slot.end().minusNanos(1).atZone(zone).toLocalDate();

        long overlapSeconds = 0;
        for (LocalDate day = firstDay; !day.isAfter(lastDay); day = day.plusDays(1)) {
            Instant windowStart = ZonedDateTime.of(day, from, zone).toInstant();
            Instant windowEnd = ZonedDateTime.of(day, to, zone).toInstant();
            if (windowEnd.isAfter(windowStart)) {
                overlapSeconds += new TimeInterval(windowStart, windowEnd).intersection(slot)
                        .map(overlap -> overlap.duration().toSeconds())
                        .orElse(0L);
            }
        }
        return (double) overlapSeconds / slot.duration().toSeconds();
    }
}
