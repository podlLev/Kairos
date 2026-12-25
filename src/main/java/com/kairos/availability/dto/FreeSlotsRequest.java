package com.kairos.availability.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/** Asks for the time windows in which all the given users are free for at least {@code durationMinutes}. */
public record FreeSlotsRequest(
        @NotEmpty @Size(max = 20) Set<@NotNull UUID> userIds,
        @NotNull Instant from,
        @NotNull Instant to,
        @NotNull @Min(5) @Max(480) Integer durationMinutes) {
}
