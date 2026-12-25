package com.kairos.availability.dto;

import com.kairos.availability.TimeInterval;

import java.time.Instant;

public record FreeInterval(Instant start, Instant end, long minutes) {

    public static FreeInterval of(TimeInterval interval) {
        return new FreeInterval(interval.start(), interval.end(), interval.duration().toMinutes());
    }
}
