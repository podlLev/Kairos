package com.kairos.scheduling.rule;

import com.kairos.availability.TimeInterval;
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
 * Prefers the core working hours (10:00-16:00 by default) of each participant, i.e. not the first or
 * last hour of the day. For one participant the score is the share of the meeting inside the core
 * hours; the rule's score is the average over all participants, each judged in their own time zone.
 */
@Component
@Order(30)
@RequiredArgsConstructor
public class ComfortRule implements ScoringRule {

    private final SchedulingProperties properties;

    @Override
    public double weight() {
        return properties.weights().comfort();
    }

    @Override
    public Optional<RuleScore> score(TimeInterval slot, ScoringContext context) {
        LocalTime from = LocalTime.of(properties.coreStartHour(), 0);
        LocalTime to = LocalTime.of(properties.coreEndHour(), 0);

        double value = context.participants().values().stream()
                .mapToDouble(user -> SlotMath.overlapFraction(slot, user.zone(), from, to))
                .average()
                .orElse(1.0);
        Reason reason = value >= 0.999 ? Reason.of("scheduling.reason.comfort.good", from.toString(), to.toString())
                : value <= 0.5 ? Reason.of("scheduling.reason.comfort.bad", from.toString(), to.toString()) : null;
        return Optional.of(RuleScore.of(value, reason));
    }
}
