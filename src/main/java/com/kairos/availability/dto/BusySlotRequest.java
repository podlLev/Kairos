package com.kairos.availability.dto;

import com.kairos.availability.BusySlotType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;

public record BusySlotRequest(
        @NotNull Instant start,
        @NotNull Instant end,

        /** Optional, defaults to PERSONAL. MEETING slots are created by the system only. */
        BusySlotType type,

        @Size(max = 200) String title) {
}
