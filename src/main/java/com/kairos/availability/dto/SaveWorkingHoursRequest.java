package com.kairos.availability.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/** The complete weekly schedule: it replaces the previous one. A day that is not listed is a day off. */
public record SaveWorkingHoursRequest(
        @NotEmpty @Size(max = 7) List<@Valid WorkingHoursEntry> days) {
}
