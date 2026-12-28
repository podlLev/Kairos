package com.kairos.meeting.dto;

import jakarta.validation.constraints.NotNull;

import java.time.Instant;

/** The chosen start; the end follows from the duration of the meeting. */
public record ConfirmMeetingRequest(@NotNull Instant start) {
}
