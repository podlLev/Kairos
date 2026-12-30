package com.kairos.scheduling;

import com.kairos.availability.TimeInterval;

import java.util.List;

/** A candidate slot with its combined score (0 to 1) and the reasons collected from the rules. */
public record ScoredSlot(TimeInterval slot, double score, List<Reason> reasons) {
}
