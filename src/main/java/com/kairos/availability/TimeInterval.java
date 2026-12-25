package com.kairos.availability;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

/** A half-open time interval [start, end). Always non-empty: {@code end} is strictly after {@code start}. */
public record TimeInterval(Instant start, Instant end) {

    public TimeInterval {
        if (start == null || end == null) {
            throw new IllegalArgumentException("start and end are required");
        }
        if (!end.isAfter(start)) {
            throw new IllegalArgumentException("end must be after start");
        }
    }

    public Duration duration() {
        return Duration.between(start, end);
    }

    /** True if the two intervals share at least one instant. Touching intervals do not overlap. */
    public boolean overlaps(TimeInterval other) {
        return start.isBefore(other.end) && other.start.isBefore(end);
    }

    public Optional<TimeInterval> intersection(TimeInterval other) {
        Instant from = start.isAfter(other.start) ? start : other.start;
        Instant to = end.isBefore(other.end) ? end : other.end;
        return to.isAfter(from) ? Optional.of(new TimeInterval(from, to)) : Optional.empty();
    }
}
