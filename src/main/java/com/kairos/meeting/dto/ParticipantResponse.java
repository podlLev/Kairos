package com.kairos.meeting.dto;

import com.kairos.meeting.ParticipantStatus;
import com.kairos.user.dto.UserSummary;

import java.time.Instant;
import java.util.UUID;

/** Either {@code user} (a registered user) or {@code externalEmail} is set. */
public record ParticipantResponse(
        UUID id,
        UserSummary user,
        String externalEmail,
        ParticipantStatus status,
        Instant respondedAt) {
}
