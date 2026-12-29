package com.kairos.scheduling.rule;

import com.kairos.availability.TimeInterval;
import com.kairos.scheduling.Reason;
import com.kairos.scheduling.RuleScore;
import com.kairos.scheduling.SchedulingProperties;
import com.kairos.scheduling.ScoringContext;
import com.kairos.scheduling.ScoringRule;
import lombok.RequiredArgsConstructor;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;

/**
 * A mild preference for earlier slots: the score falls linearly from 1 at the start of the search window
 * to 0 at its end. It also acts as a tie-breaker between otherwise equal slots.
 */
@Component
@Order(50)
@RequiredArgsConstructor
public class SoonerRule implements ScoringRule {

    private final SchedulingProperties properties;

    @Override
    public double weight() {
        return properties.weights().sooner();
    }

    @Override
    public Optional<RuleScore> score(TimeInterval slot, ScoringContext context) {
        TimeInterval window = context.window();
        double elapsed = Duration.between(window.start(), slot.start()).toSeconds();
        double value = 1.0 - elapsed / window.duration().toSeconds();
        value = Math.max(0.0, Math.min(1.0, value));
        Reason reason = value >= 0.9 ? Reason.of("scheduling.reason.sooner") : null;
        return Optional.of(RuleScore.of(value, reason));
    }
}
