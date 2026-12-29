package com.kairos.scheduling.rule;

import com.kairos.availability.TimeInterval;
import com.kairos.availability.UserAvailability;
import com.kairos.scheduling.Reason;
import com.kairos.scheduling.RuleScore;
import com.kairos.scheduling.SchedulingProperties;
import com.kairos.scheduling.ScoringContext;
import com.kairos.scheduling.ScoringRule;
import com.kairos.scheduling.SlotMath;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.LocalTime;
import java.util.Optional;

/**
 * Avoids the lunch break of each participant (in their own time zone). For one participant the score
 * is {@code 1 - overlap / duration}; the rule's score is the average over all participants.
 */
@Component
@Order(20)
@RequiredArgsConstructor
public class LunchRule implements ScoringRule {

    private final SchedulingProperties properties;

    @Override
    public double weight() {
        return properties.weights().lunch();
    }

    @Override
    public Optional<RuleScore> score(TimeInterval slot, ScoringContext context) {
        LocalTime from = LocalTime.of(properties.lunchStartHour(), 0);
        LocalTime to = LocalTime.of(properties.lunchEndHour(), 0);

        double value = context.participants().values().stream()
                .mapToDouble(user -> 1.0 - lunchOverlap(slot, user, from, to))
                .average()
                .orElse(1.0);
        Reason reason = value < 0.999 ? Reason.of("scheduling.reason.lunch.bad") : null;
        return Optional.of(RuleScore.of(value, reason));
    }

    private static double lunchOverlap(TimeInterval slot, UserAvailability user, LocalTime from, LocalTime to) {
        return SlotMath.overlapFraction(slot, user.zone(), from, to);
    }
}
