package com.kairos.availability;

import java.time.ZoneId;
import java.util.List;

/** One user's time zone and the intervals (normalized, in UTC) in which they are free. */
public record UserAvailability(ZoneId zone, List<TimeInterval> free) {
}
