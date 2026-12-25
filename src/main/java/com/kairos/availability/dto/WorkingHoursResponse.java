package com.kairos.availability.dto;

import java.util.List;

/**
 * @param timeZone      the zone in which the times are interpreted (the user's own zone)
 * @param usingDefaults true if the user has not configured anything and the default schedule applies
 */
public record WorkingHoursResponse(String timeZone, boolean usingDefaults, List<WorkingHoursEntry> days) {
}
