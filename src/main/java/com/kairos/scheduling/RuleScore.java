package com.kairos.scheduling;

/**
 * The verdict of one rule on one slot.
 *
 * @param value  from 0 (worst) to 1 (best)
 * @param reason optional explanation shown to the user; null when there is nothing noteworthy to say
 */
public record RuleScore(double value, Reason reason) {

    public RuleScore {
        if (value < 0.0 || value > 1.0) {
            throw new IllegalArgumentException("A rule score must be between 0 and 1: " + value);
        }
    }

    public static RuleScore of(double value) {
        return new RuleScore(value, null);
    }

    public static RuleScore of(double value, Reason reason) {
        return new RuleScore(value, reason);
    }
}
