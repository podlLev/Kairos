package com.kairos.scheduling;

import com.kairos.availability.TimeInterval;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static com.kairos.scheduling.TestScheduling.context;
import static com.kairos.scheduling.TestScheduling.slot;
import static com.kairos.scheduling.TestScheduling.user;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

class SlotScorerTest {

    private final TimeInterval slot = slot("10:00", "11:00");
    private final ScoringContext ctx = context(SchedulingPreferences.none(), user("UTC", slot("09:00", "18:00")));

    @Test
    void theScoreIsTheWeightedAverageOfTheRules() {
        SlotScorer scorer = new SlotScorer(List.of(rule(3.0, 1.0, null), rule(1.0, 0.0, null)));

        assertThat(scorer.score(slot, ctx).score()).isCloseTo(0.75, within(1e-9));
    }

    @Test
    void ruleThatDoesNotApplyIsIgnoredInsteadOfCountedAsZero() {
        ScoringRule absent = new ScoringRule() {
            @Override
            public double weight() {
                return 100.0;
            }

            @Override
            public Optional<RuleScore> score(TimeInterval slot, ScoringContext context) {
                return Optional.empty();
            }
        };
        SlotScorer scorer = new SlotScorer(List.of(rule(1.0, 0.8, null), absent));

        assertThat(scorer.score(slot, ctx).score()).isCloseTo(0.8, within(1e-9));
    }

    @Test
    void collectsTheReasonsInRuleOrder() {
        SlotScorer scorer = new SlotScorer(List.of(
                rule(1.0, 1.0, Reason.of("first")), rule(1.0, 1.0, null), rule(1.0, 1.0, Reason.of("third"))));

        assertThat(scorer.score(slot, ctx).reasons()).extracting(Reason::key).containsExactly("first", "third");
    }

    @Test
    void withoutApplicableRulesTheScoreIsZero() {
        assertThat(new SlotScorer(List.of()).score(slot, ctx).score()).isEqualTo(0.0);
    }

    @Test
    void aRuleScoreMustStayBetweenZeroAndOne() {
        assertThatThrownBy(() -> RuleScore.of(1.2)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> RuleScore.of(-0.1)).isInstanceOf(IllegalArgumentException.class);
    }

    private static ScoringRule rule(double weight, double value, Reason reason) {
        return new ScoringRule() {
            @Override
            public double weight() {
                return weight;
            }

            @Override
            public Optional<RuleScore> score(TimeInterval slot, ScoringContext context) {
                return Optional.of(RuleScore.of(value, reason));
            }
        };
    }
}
