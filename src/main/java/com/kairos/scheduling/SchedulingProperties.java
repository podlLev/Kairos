package com.kairos.scheduling;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

/**
 * Tunable parameters of the slot search ({@code app.scheduling.*}). The defaults describe a typical
 * office day; hours are local to each participant.
 *
 * @param step          distance between candidate start times
 * @param minUsefulGap  a free gap shorter than this (but not empty) is considered awkward
 * @param coreStartHour start of the core working hours, preferred for meetings
 * @param coreEndHour   end of the core working hours
 * @param lunchStartHour start of the lunch break
 * @param lunchEndHour   end of the lunch break
 */
@ConfigurationProperties(prefix = "app.scheduling")
public record SchedulingProperties(
        @DefaultValue("15m") Duration step,
        @DefaultValue("5") int defaultLimit,
        @DefaultValue("10") int maxLimit,
        @DefaultValue("45m") Duration minUsefulGap,
        @DefaultValue("10") int coreStartHour,
        @DefaultValue("16") int coreEndHour,
        @DefaultValue("12") int lunchStartHour,
        @DefaultValue("13") int lunchEndHour,
        @DefaultValue Weights weights) {

    /** Relative importance of each scoring rule. Only the ratios matter. */
    public record Weights(
            @DefaultValue("3.0") double preferredTime,
            @DefaultValue("2.0") double lunch,
            @DefaultValue("1.5") double comfort,
            @DefaultValue("1.0") double fragmentation,
            @DefaultValue("0.5") double sooner) {
    }
}
