package com.kairos.scheduling;

import com.kairos.availability.TimeInterval;

import java.util.Optional;

/**
 * One criterion of the slot search (Strategy pattern). A new criterion is added by writing a new
 * implementation: the scorer and the services do not change (open/closed principle).
 */
public interface ScoringRule {

    /** Relative importance of this rule; the final score is the weighted average of all rules. */
    double weight();

    /** The verdict on a slot, or empty if the rule does not apply (e.g. no preference was given). */
    Optional<RuleScore> score(TimeInterval slot, ScoringContext context);
}
