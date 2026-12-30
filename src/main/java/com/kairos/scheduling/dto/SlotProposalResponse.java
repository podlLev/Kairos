package com.kairos.scheduling.dto;

import java.time.Instant;
import java.util.UUID;

/** A suggested slot. {@code score} is a percentage from 0 to 100. */
public record SlotProposalResponse(
        UUID id,
        Instant start,
        Instant end,
        double score,
        String explanation,
        boolean selected) {
}
