package com.kairos.scheduling;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.Set;

/**
 * What the organizer prefers, expressed in the organizer's own time zone. Every part is optional:
 * no days means any day, no times means any time of day. The AI module fills this from free text.
 */
public record SchedulingPreferences(Set<DayOfWeek> preferredDays, LocalTime preferredFrom, LocalTime preferredTo) {

    public static SchedulingPreferences none() {
        return new SchedulingPreferences(Set.of(), null, null);
    }

    public boolean hasDays() {
        return preferredDays != null && !preferredDays.isEmpty();
    }

    public boolean hasTimeRange() {
        return preferredFrom != null && preferredTo != null;
    }

    public boolean isEmpty() {
        return !hasDays() && !hasTimeRange();
    }
}
