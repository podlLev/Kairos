package com.kairos.scheduling.dto;

import com.kairos.scheduling.SchedulingPreferences;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

/**
 * @param from        start of the search window (a start in the past is moved to now)
 * @param to          end of the search window, at most 31 days after the start
 * @param preferences optional wishes of the organizer
 * @param limit       how many alternatives to return (default 5, at most 10)
 */
public record SuggestSlotsRequest(
        @NotNull Instant from,
        @NotNull Instant to,
        SchedulingPreferences preferences,
        @Min(1) @Max(10) Integer limit) {
}
