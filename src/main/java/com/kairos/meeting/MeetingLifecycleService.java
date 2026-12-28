package com.kairos.meeting;

import com.kairos.availability.BusySlotRepository;
import com.kairos.availability.FreeIntervalService;
import com.kairos.availability.TimeInterval;
import com.kairos.common.exception.BadRequestException;
import com.kairos.common.exception.ConflictException;
import com.kairos.common.exception.ResourceNotFoundException;
import com.kairos.meeting.dto.ConfirmMeetingRequest;
import com.kairos.meeting.dto.MeetingResponse;
import com.kairos.room.Room;
import com.kairos.room.RoomRepository;
import com.kairos.security.AuthenticatedUser;
import com.kairos.user.User;
import com.kairos.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Confirming and cancelling meetings. Confirming is where double bookings are prevented: the people
 * (and the room) are locked, then every participant must be free at the chosen time.
 */
@Service
@RequiredArgsConstructor
public class MeetingLifecycleService {

    private final MeetingRepository meetings;
    private final ParticipantRepository participants;
    private final UserRepository users;
    private final RoomRepository rooms;
    private final BusySlotRepository busySlots;
    private final FreeIntervalService freeIntervals;
    private final MeetingAccessPolicy access;
    private final MeetingAssembler assembler;
    private final MeetingNotifier notifier;
    private final Clock clock;

    @Transactional
    public MeetingResponse confirm(UUID meetingId, ConfirmMeetingRequest request, AuthenticatedUser actor) {
        Meeting meeting = find(meetingId);
        access.assertCanManage(meeting, actor);
        if (meeting.getStatus() != MeetingStatus.DRAFT && meeting.getStatus() != MeetingStatus.PROPOSED) {
            throw new ConflictException("Only a draft or proposed meeting can be confirmed");
        }

        Instant start = request.start();
        Duration duration = Duration.ofMinutes(meeting.getDurationMinutes());
        Instant end = start.plus(duration);
        if (!start.isAfter(clock.instant())) {
            throw new BadRequestException("The start must be in the future");
        }

        List<Participant> all = participants.findByMeetingIdOrderByCreatedAtAsc(meetingId);
        if (all.size() < 2) {
            throw new BadRequestException("A meeting needs at least one participant besides the organizer");
        }
        List<User> internal = all.stream().map(Participant::getUser).filter(Objects::nonNull).toList();
        Set<UUID> internalIds = internal.stream().map(User::getId).collect(Collectors.toSet());

        // Serialize concurrent bookings of the same people and of the same room.
        users.lockAllByIdOrderById(internalIds);
        requireRoomAvailable(meeting, all.size(), start, end);
        if (freeIntervals.commonFreeIntervals(internalIds, new TimeInterval(start, end), duration).isEmpty()) {
            throw new ConflictException("Not all participants are free at the chosen time");
        }

        meeting.setStartTime(start);
        meeting.setEndTime(end);
        meeting.setStatus(MeetingStatus.CONFIRMED);
        busySlots.saveAll(internal.stream().map(user -> MeetingBusySlots.forMeeting(meeting, user)).toList());

        notifier.invited(meeting, MeetingService.otherInternalUserIds(all, actor));
        return assembler.toResponse(meeting, all);
    }

    @Transactional
    public MeetingResponse cancel(UUID meetingId, AuthenticatedUser actor) {
        Meeting meeting = find(meetingId);
        access.assertCanManage(meeting, actor);
        if (meeting.getStatus() == MeetingStatus.CANCELLED) {
            throw new ConflictException("The meeting is already cancelled");
        }

        boolean wasConfirmed = meeting.getStatus() == MeetingStatus.CONFIRMED;
        meeting.setStatus(MeetingStatus.CANCELLED);
        List<Participant> all = participants.findByMeetingIdOrderByCreatedAtAsc(meetingId);
        if (wasConfirmed) {
            // Free the calendars. Nobody was told about a meeting that was never confirmed.
            busySlots.deleteByMeetingId(meetingId);
            notifier.cancelled(meeting, MeetingService.otherInternalUserIds(all, actor));
        }
        return assembler.toResponse(meeting, all);
    }

    private void requireRoomAvailable(Meeting meeting, int attendees, Instant start, Instant end) {
        if (meeting.getRoom() == null) {
            return;
        }
        Room room = rooms.findByIdForUpdate(meeting.getRoom().getId())
                .orElseThrow(() -> new ResourceNotFoundException("Room not found"));
        if (!room.isActive()) {
            throw new BadRequestException("The room is not active");
        }
        if (attendees > room.getCapacity()) {
            throw new BadRequestException(
                    "The room fits " + room.getCapacity() + " people but the meeting has " + attendees + " participants");
        }
        if (meetings.existsConfirmedInRoom(room.getId(), start, end)) {
            throw new ConflictException("The room is already booked at the chosen time");
        }
    }

    private Meeting find(UUID id) {
        return meetings.findById(id).orElseThrow(() -> new ResourceNotFoundException("Meeting not found"));
    }
}
