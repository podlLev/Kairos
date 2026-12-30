package com.kairos.scheduling;

import com.kairos.availability.TimeInterval;
import com.kairos.availability.UserAvailability;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Shared fixtures for the scheduling tests. */
public final class TestScheduling {

    private TestScheduling() {
    }

    public static SchedulingProperties properties() {
        return new SchedulingProperties(Duration.ofMinutes(15), 5, 10, Duration.ofMinutes(45),
                10, 16, 12, 13, new SchedulingProperties.Weights(3.0, 2.0, 1.5, 1.0, 0.5));
    }

    public static TimeInterval interval(String from, String to) {
        return new TimeInterval(Instant.parse(from), Instant.parse(to));
    }

    /** A slot on Monday 2030-01-14 (UTC), e.g. {@code slot("11:00", "12:00")}. */
    public static TimeInterval slot(String from, String to) {
        return interval("2030-01-14T" + from + ":00Z", "2030-01-14T" + to + ":00Z");
    }

    public static UserAvailability user(String zone, TimeInterval... free) {
        return new UserAvailability(ZoneId.of(zone), List.of(free));
    }

    public static ScoringContext context(SchedulingPreferences preferences, UserAvailability... users) {
        Map<UUID, UserAvailability> participants = new LinkedHashMap<>();
        for (UserAvailability user : users) {
            participants.put(UUID.randomUUID(), user);
        }
        return new ScoringContext(participants,
                interval("2030-01-14T00:00:00Z", "2030-01-21T00:00:00Z"), ZoneId.of("UTC"), preferences);
    }
}
