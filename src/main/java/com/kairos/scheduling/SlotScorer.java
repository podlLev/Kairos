package com.kairos.scheduling;

import com.kairos.availability.TimeInterval;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Combines all {@link ScoringRule}s into one score: the weighted average
 * {@code sum(weight * value) / sum(weight)} over the rules that apply to the slot. The result is
 * between 0 and 1.
 */
@Component
public class SlotScorer {

    private final List<ScoringRule> rules;

    public SlotScorer(List<ScoringRule> rules) {
        this.rules = List.copyOf(rules);
    }

    public ScoredSlot score(TimeInterval slot, ScoringContext context) {
        double weighted = 0.0;
        double totalWeight = 0.0;
        List<Reason> reasons = new ArrayList<>();

        for (ScoringRule rule : rules) {
            Optional<RuleScore> verdict = rule.score(slot, context);
            if (verdict.isEmpty()) {
                continue;
            }
            weighted += rule.weight() * verdict.get().value();
            totalWeight += rule.weight();
            if (verdict.get().reason() != null) {
                reasons.add(verdict.get().reason());
            }
        }
        return new ScoredSlot(slot, totalWeight == 0.0 ? 0.0 : weighted / totalWeight, reasons);
    }
}
