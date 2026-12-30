package com.kairos.scheduling.rule;

import com.kairos.availability.TimeInterval;
import com.kairos.availability.UserAvailability;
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
 * Avoids leaving awkward short "windows" in a participant's day. The slot sits inside one of the
 * participant's free intervals and splits it into a gap before and a gap after. A gap is awkward if
 * it is not empty but shorter than the minimum useful gap (45 minutes by default). For one participant
 * the score is {@code 1 - awkwardGaps / 2}; the rule's score is the average over all participants.
 */
@Component
@Order(40)
@RequiredArgsConstructor
public class FragmentationRule implements ScoringRule {

    private final SchedulingProperties properties;

    @Override
    public double weight() {
        return properties.weights().fragmentation();
    }

    @Override
    public Optional<RuleScore> score(TimeInterval slot, ScoringContext context) {
        Duration minimum = properties.minUsefulGap();
        double value = context.participants().values().stream()
                .mapToDouble(user -> 1.0 - awkwardGaps(slot, user, minimum) / 2.0)
                .average()
                .orElse(1.0);
        Reason reason = value >= 0.999
                ? Reason.of("scheduling.reason.fragmentation.good")
                : Reason.of("scheduling.reason.fragmentation.bad", minimum.toMinutes());
        return Optional.of(RuleScore.of(value, reason));
    }

    private static int awkwardGaps(TimeInterval slot, UserAvailability user, Duration minimum) {
        return user.free().stream()
                .filter(free -> !free.start().isAfter(slot.start()) && !free.end().isBefore(slot.end()))
                .findFirst()
                .map(free -> awkward(Duration.between(free.start(), slot.start()), minimum)
                        + awkward(Duration.between(slot.end(), free.end()), minimum))
                .orElse(0);
    }

    private static int awkward(Duration gap, Duration minimum) {
        return !gap.isZero() && gap.compareTo(minimum) < 0 ? 1 : 0;
    }
}
