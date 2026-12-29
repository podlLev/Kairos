package com.kairos.scheduling;

import com.kairos.availability.TimeInterval;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Cuts free intervals into candidate slots: every start on a fixed grid (15 minutes by default)
 * at which a meeting of the given duration still fits.
 */
@Component
@RequiredArgsConstructor
public class CandidateGenerator {

    private final SchedulingProperties properties;

    public List<TimeInterval> generate(List<TimeInterval> freeIntervals, Duration duration) {
        long stepSeconds = properties.step().toSeconds();
        List<TimeInterval> candidates = new ArrayList<>();
        for (TimeInterval free : freeIntervals) {
            Instant start = alignUp(free.start(), stepSeconds);
            while (!start.plus(duration).isAfter(free.end())) {
                candidates.add(new TimeInterval(start, start.plus(duration)));
                start = start.plusSeconds(stepSeconds);
            }
        }
        return candidates;
    }

    /** The first grid point that is not before {@code instant}. The grid is anchored at the epoch (UTC). */
    static Instant alignUp(Instant instant, long stepSeconds) {
        long seconds = instant.getEpochSecond();
        long aligned = Math.floorDiv(seconds, stepSeconds) * stepSeconds;
        if (aligned < seconds || instant.getNano() > 0) {
            aligned += stepSeconds;
        }
        return Instant.ofEpochSecond(aligned);
    }
}
