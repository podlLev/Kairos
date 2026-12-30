package com.kairos.scheduling;

import org.junit.jupiter.api.Test;

import java.util.List;

import static com.kairos.scheduling.TestScheduling.slot;
import static org.assertj.core.api.Assertions.assertThat;

class TopSlotSelectorTest {

    private final TopSlotSelector selector = new TopSlotSelector();

    @Test
    void picksTheHighestScoresFirst() {
        List<ScoredSlot> top = selector.select(List.of(
                scored("09:00", "10:00", 0.2), scored("11:00", "12:00", 0.9), scored("14:00", "15:00", 0.5)), 2);

        assertThat(top).extracting(ScoredSlot::score).containsExactly(0.9, 0.5);
    }

    @Test
    void breaksTiesInFavourOfTheEarlierSlot() {
        List<ScoredSlot> top = selector.select(List.of(
                scored("14:00", "15:00", 0.8), scored("10:00", "11:00", 0.8)), 1);

        assertThat(top.get(0).slot()).isEqualTo(slot("10:00", "11:00"));
    }

    @Test
    void skipsSlotsThatOverlapAnAlreadyChosenOne() {
        List<ScoredSlot> top = selector.select(List.of(
                scored("10:00", "11:00", 0.9), scored("10:15", "11:15", 0.89), scored("11:00", "12:00", 0.7)), 5);

        assertThat(top).extracting(ScoredSlot::slot).containsExactly(slot("10:00", "11:00"), slot("11:00", "12:00"));
    }

    @Test
    void returnsFewerSlotsWhenThereAreNotEnoughDistinctOnes() {
        assertThat(selector.select(List.of(scored("10:00", "11:00", 0.9)), 5)).hasSize(1);
        assertThat(selector.select(List.of(), 5)).isEmpty();
    }

    private static ScoredSlot scored(String from, String to, double score) {
        return new ScoredSlot(slot(from, to), score, List.of());
    }
}
