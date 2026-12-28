package com.kairos.meeting.dto;

import com.kairos.meeting.ParticipantStatus;
import jakarta.validation.constraints.NotNull;

/** The answer of an invited participant: ACCEPTED or DECLINED. */
public record RespondRequest(@NotNull ParticipantStatus status) {
}
