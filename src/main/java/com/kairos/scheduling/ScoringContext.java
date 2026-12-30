package com.kairos.scheduling;

import com.kairos.availability.TimeInterval;
import com.kairos.availability.UserAvailability;

import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;

/**
 * Everything a rule may look at besides the slot itself.
 *
 * @param participants  the registered participants with their zones and free intervals
 * @param window        the whole search window
 * @param organizerZone the zone in which {@code preferences} are expressed
 */
public record ScoringContext(
        Map<UUID, UserAvailability> participants,
        TimeInterval window,
        ZoneId organizerZone,
        SchedulingPreferences preferences) {
}
