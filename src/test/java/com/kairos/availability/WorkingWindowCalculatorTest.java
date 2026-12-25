package com.kairos.availability;

import com.kairos.availability.dto.WorkingHoursEntry;
import org.junit.jupiter.api.Test;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WorkingWindowCalculatorTest {

    private static final ZoneId KYIV = ZoneId.of("Europe/Kyiv");
    private static final ZoneId UTC = ZoneId.of("UTC");

    private final WorkingWindowCalculator calculator = new WorkingWindowCalculator();

    @Test
    void usesTheZoneOfTheUserInWinter() {
        // Monday 2030-01-14, Kyiv is UTC+2
        List<TimeInterval> windows = calculator.windows(
                DefaultWorkingHours.ENTRIES, KYIV, range("2030-01-14T00:00:00Z", "2030-01-15T00:00:00Z"));

        assertThat(windows).containsExactly(range("2030-01-14T07:00:00Z", "2030-01-14T16:00:00Z"));
    }

    @Test
    void followsDaylightSavingTime() {
        // Kyiv switches to UTC+3 on Sunday 2027-03-28: the same local hours move one hour earlier in UTC.
        List<TimeInterval> windows = calculator.windows(
                DefaultWorkingHours.ENTRIES, KYIV, range("2027-03-26T00:00:00Z", "2027-03-30T00:00:00Z"));

        assertThat(windows).containsExactly(
                range("2027-03-26T07:00:00Z", "2027-03-26T16:00:00Z"),   // Friday, UTC+2
                range("2027-03-29T06:00:00Z", "2027-03-29T15:00:00Z"));  // Monday, UTC+3
    }

    @Test
    void skipsDaysWithoutWorkingHours() {
        // 2030-01-12 is a Saturday, 2030-01-13 a Sunday
        assertThat(calculator.windows(DefaultWorkingHours.ENTRIES, UTC,
                range("2030-01-12T00:00:00Z", "2030-01-14T00:00:00Z"))).isEmpty();
    }

    @Test
    void clipsWindowsToTheRequestedRange() {
        List<TimeInterval> windows = calculator.windows(
                DefaultWorkingHours.ENTRIES, UTC, range("2030-01-14T12:00:00Z", "2030-01-14T13:30:00Z"));

        assertThat(windows).containsExactly(range("2030-01-14T12:00:00Z", "2030-01-14T13:30:00Z"));
    }

    @Test
    void usesTheSuppliedScheduleInsteadOfTheDefault() {
        List<WorkingHoursEntry> tuesdayOnly = List.of(
                new WorkingHoursEntry(DayOfWeek.TUESDAY, LocalTime.of(8, 0), LocalTime.of(12, 0)));

        List<TimeInterval> windows = calculator.windows(
                tuesdayOnly, UTC, range("2030-01-14T00:00:00Z", "2030-01-17T00:00:00Z"));

        assertThat(windows).containsExactly(range("2030-01-15T08:00:00Z", "2030-01-15T12:00:00Z"));
    }

    private static TimeInterval range(String from, String to) {
        return new TimeInterval(Instant.parse(from), Instant.parse(to));
    }
}
