package com.kairos.availability;

import com.kairos.availability.dto.WorkingHoursEntry;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

/**
 * Schedule assumed for users who have not configured working hours yet: Monday to Friday,
 * 09:00-18:00 in the user's time zone. Without it a freshly registered user could never be scheduled.
 */
public final class DefaultWorkingHours {

    public static final List<WorkingHoursEntry> ENTRIES = List.of(
            entry(DayOfWeek.MONDAY),
            entry(DayOfWeek.TUESDAY),
            entry(DayOfWeek.WEDNESDAY),
            entry(DayOfWeek.THURSDAY),
            entry(DayOfWeek.FRIDAY));

    private DefaultWorkingHours() {
    }

    private static WorkingHoursEntry entry(DayOfWeek day) {
        return new WorkingHoursEntry(day, LocalTime.of(9, 0), LocalTime.of(18, 0));
    }
}
