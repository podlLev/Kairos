package com.kairos.scheduling.rule;

import com.kairos.availability.TimeInterval;
import com.kairos.scheduling.Reason;
import com.kairos.scheduling.RuleScore;
import com.kairos.scheduling.SchedulingPreferences;
import com.kairos.scheduling.SchedulingProperties;
import com.kairos.scheduling.ScoringContext;
import com.kairos.scheduling.ScoringRule;
import com.kairos.scheduling.SlotMath;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Matches the organizer's stated preferences (days of the week and a time-of-day range, in the
 * organizer's zone). Applies only when the organizer stated a preference. The score is the
 * average of the day match (1 or 0) and the share of the slot that lies inside the time range.
 */
@Component
@Order(10)
@RequiredArgsConstructor
public class PreferredTimeRule implements ScoringRule {

    private final SchedulingProperties properties;

    @Override
    public double weight() {
        return properties.weights().preferredTime();
    }

    @Override
    public Optional<RuleScore> score(TimeInterval slot, ScoringContext context) {
        SchedulingPreferences preferences = context.preferences();
        if (preferences == null || preferences.isEmpty()) {
            return Optional.empty();
        }

        double total = 0;
        int parts = 0;
        if (preferences.hasDays()) {
            boolean dayMatches = preferences.preferredDays()
                    .contains(slot.start().atZone(context.organizerZone()).getDayOfWeek());
            total += dayMatches ? 1.0 : 0.0;
            parts++;
        }
        if (preferences.hasTimeRange()) {
            total += overlapShare(slot, context, preferences);
            parts++;
        }

        double value = total / parts;
        Reason reason = value >= 0.999 ? Reason.of("scheduling.reason.preferred.good")
                : value <= 0.5 ? Reason.of("scheduling.reason.preferred.bad") : null;
        return Optional.of(RuleScore.of(value, reason));
    }

    private static double overlapShare(TimeInterval slot, ScoringContext context, SchedulingPreferences preferences) {
        return SlotMath.overlapFraction(
                slot, context.organizerZone(), preferences.preferredFrom(), preferences.preferredTo());
    }
}
