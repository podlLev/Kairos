package com.kairos.meeting.dto;

import com.kairos.meeting.MeetingStatus;

import java.time.Instant;
import java.util.UUID;

/** Compact view used in lists. */
public record MeetingSummary(
        UUID id,
        String title,
        Instant start,
        Instant end,
        int durationMinutes,
        MeetingStatus status,
        UUID organizerId,
        Instant createdAt) {
}
