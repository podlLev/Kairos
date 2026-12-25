package com.kairos.availability;

import com.kairos.availability.dto.WorkingHoursEntry;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Turns a weekly schedule into concrete UTC intervals for a date range. Days are resolved in the
 * user's own time zone, so daylight-saving changes are handled correctly. Windows that would
 * cross midnight are not supported.
 */
@Component
public class WorkingWindowCalculator {

    public List<TimeInterval> windows(Collection<WorkingHoursEntry> schedule, ZoneId zone, TimeInterval range) {
        Map<DayOfWeek, WorkingHoursEntry> byDay = new EnumMap<>(DayOfWeek.class);
        schedule.forEach(entry -> byDay.put(entry.dayOfWeek(), entry));

        LocalDate firstDay = range.start().atZone(zone).toLocalDate();
        LocalDate lastDay = range.end().atZone(zone).toLocalDate();

        List<TimeInterval> windows = new ArrayList<>();
        for (LocalDate day = firstDay; !day.isAfter(lastDay); day = day.plusDays(1)) {
            WorkingHoursEntry entry = byDay.get(day.getDayOfWeek());
            if (entry == null) {
                continue;
            }
            Instant start = ZonedDateTime.of(day, entry.startTime(), zone).toInstant();
            Instant end = ZonedDateTime.of(day, entry.endTime(), zone).toInstant();
            if (end.isAfter(start)) {
                new TimeInterval(start, end).intersection(range).ifPresent(windows::add);
            }
        }
        return windows;
    }
}
