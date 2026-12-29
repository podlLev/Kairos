package com.kairos.scheduling;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Picks the best slots greedily: highest score first (the earlier one on a tie), skipping any slot
 * that overlaps one already chosen, so the user gets genuinely different alternatives instead of
 * the same hour shifted by 15 minutes.
 */
@Component
public class TopSlotSelector {

    public List<ScoredSlot> select(List<ScoredSlot> scored, int limit) {
        List<ScoredSlot> sorted = new ArrayList<>(scored);
        sorted.sort(Comparator.comparingDouble(ScoredSlot::score).reversed()
                .thenComparing(candidate -> candidate.slot().start()));

        List<ScoredSlot> chosen = new ArrayList<>();
        for (ScoredSlot candidate : sorted) {
            if (chosen.size() >= limit) {
                break;
            }
            boolean overlapsChosen = chosen.stream().anyMatch(picked -> picked.slot().overlaps(candidate.slot()));
            if (!overlapsChosen) {
                chosen.add(candidate);
            }
        }
        return chosen;
    }
}
