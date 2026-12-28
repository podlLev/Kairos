package com.kairos.meeting;

import com.kairos.meeting.dto.MeetingResponse;
import com.kairos.meeting.dto.MeetingSummary;
import com.kairos.meeting.dto.ParticipantResponse;
import com.kairos.room.RoomMapper;
import com.kairos.user.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

/** Builds API responses. Must be called inside a transaction: it reads lazy associations. */
@Component
@RequiredArgsConstructor
public class MeetingAssembler {

    private final UserMapper userMapper;
    private final RoomMapper roomMapper;

    public MeetingResponse toResponse(Meeting meeting, List<Participant> participants) {
        return new MeetingResponse(
                meeting.getId(),
                meeting.getTitle(),
                meeting.getDescription(),
                userMapper.toSummary(meeting.getOrganizer()),
                meeting.getRoom() == null ? null : roomMapper.toResponse(meeting.getRoom()),
                meeting.getStartTime(),
                meeting.getEndTime(),
                meeting.getDurationMinutes(),
                meeting.getStatus(),
                participants.stream().map(this::toParticipant).toList(),
                meeting.getCreatedAt());
    }

    public MeetingSummary toSummary(Meeting meeting) {
        return new MeetingSummary(
                meeting.getId(),
                meeting.getTitle(),
                meeting.getStartTime(),
                meeting.getEndTime(),
                meeting.getDurationMinutes(),
                meeting.getStatus(),
                meeting.getOrganizer().getId(),
                meeting.getCreatedAt());
    }

    private ParticipantResponse toParticipant(Participant participant) {
        return new ParticipantResponse(
                participant.getId(),
                participant.getUser() == null ? null : userMapper.toSummary(participant.getUser()),
                participant.getExternalEmail(),
                participant.getStatus(),
                participant.getRespondedAt());
    }
}
