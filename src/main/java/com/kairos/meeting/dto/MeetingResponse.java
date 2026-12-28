package com.kairos.meeting.dto;

import com.kairos.meeting.MeetingStatus;
import com.kairos.room.dto.RoomResponse;
import com.kairos.user.dto.UserSummary;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MeetingResponse(
        UUID id,
        String title,
        String description,
        UserSummary organizer,
        RoomResponse room,
        Instant start,
        Instant end,
        int durationMinutes,
        MeetingStatus status,
        List<ParticipantResponse> participants,
        Instant createdAt) {
}
