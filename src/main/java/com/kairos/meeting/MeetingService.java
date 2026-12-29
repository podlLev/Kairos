package com.kairos.meeting;

import com.kairos.common.exception.BadRequestException;
import com.kairos.common.exception.ConflictException;
import com.kairos.common.exception.ResourceNotFoundException;
import com.kairos.common.web.PageResponse;
import com.kairos.common.web.SortValidator;
import com.kairos.meeting.dto.CreateMeetingRequest;
import com.kairos.meeting.dto.MeetingResponse;
import com.kairos.meeting.dto.MeetingSummary;
import com.kairos.meeting.dto.UpdateMeetingRequest;
import com.kairos.room.Room;
import com.kairos.room.RoomRepository;
import com.kairos.security.AuthenticatedUser;
import com.kairos.user.User;
import com.kairos.user.UserNotFoundException;
import com.kairos.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** Creating, reading and editing meetings. Time is chosen later, by {@link MeetingLifecycleService}. */
@Service
@RequiredArgsConstructor
public class MeetingService {

    public static final int MAX_ATTENDEES = 50;
    private static final Set<String> SORTABLE = Set.of("startTime", "createdAt", "title");

    private final MeetingRepository meetings;
    private final ParticipantRepository participants;
    private final UserRepository users;
    private final RoomRepository rooms;
    private final ParticipantResolver resolver;
    private final MeetingAccessPolicy access;
    private final MeetingAssembler assembler;
    private final MeetingNotifier notifier;
    private final ProposalInvalidator invalidator;

    @Transactional
    public MeetingResponse create(CreateMeetingRequest request, AuthenticatedUser actor) {
        User organizer = users.findById(actor.id()).orElseThrow(UserNotFoundException::new);
        ParticipantResolver.Attendees attendees = resolver.resolve(
                request.participantUserIds(), request.externalEmails(), organizer.getId());
        if (1 + attendees.size() > MAX_ATTENDEES) {
            throw new BadRequestException("A meeting can have at most " + MAX_ATTENDEES + " participants");
        }
        Room room = findActiveRoom(request.roomId());

        Meeting meeting = meetings.save(Meeting.builder()
                .title(request.title().trim())
                .description(request.description())
                .organizer(organizer)
                .room(room)
                .durationMinutes(request.durationMinutes())
                .status(MeetingStatus.DRAFT)
                .build());

        List<Participant> rows = new ArrayList<>();
        rows.add(Participant.builder().meeting(meeting).user(organizer).status(ParticipantStatus.ACCEPTED).build());
        attendees.internal().forEach(user -> rows.add(Participant.builder().meeting(meeting).user(user).build()));
        attendees.external().forEach(email -> rows.add(Participant.builder().meeting(meeting).externalEmail(email).build()));
        participants.saveAll(rows);

        return assembler.toResponse(meeting, participants.findByMeetingIdOrderByCreatedAtAsc(meeting.getId()));
    }

    @Transactional(readOnly = true)
    public MeetingResponse get(UUID id, AuthenticatedUser actor) {
        Meeting meeting = find(id);
        access.assertCanView(meeting, actor);
        return assembler.toResponse(meeting, participants.findByMeetingIdOrderByCreatedAtAsc(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<MeetingSummary> list(MeetingStatus status, AuthenticatedUser actor, Pageable pageable) {
        Pageable safe = SortValidator.restrict(pageable, SORTABLE, Sort.by("createdAt").descending());
        Page<Meeting> page = status == null
                ? meetings.findVisibleTo(actor.id(), safe)
                : meetings.findVisibleToByStatus(actor.id(), status, safe);
        return PageResponse.from(page.map(assembler::toSummary));
    }

    @Transactional
    public MeetingResponse update(UUID id, UpdateMeetingRequest request, AuthenticatedUser actor) {
        Meeting meeting = find(id);
        access.assertCanManage(meeting, actor);
        if (meeting.getStatus() == MeetingStatus.CANCELLED) {
            throw new ConflictException("A cancelled meeting cannot be changed");
        }

        boolean confirmed = meeting.getStatus() == MeetingStatus.CONFIRMED;
        UUID currentRoomId = meeting.getRoom() == null ? null : meeting.getRoom().getId();
        if (confirmed && (request.durationMinutes() != meeting.getDurationMinutes()
                || !Objects.equals(request.roomId(), currentRoomId))) {
            throw new BadRequestException(
                    "The duration and the room of a confirmed meeting cannot be changed; cancel it and create a new one");
        }

        meeting.setTitle(request.title().trim());
        meeting.setDescription(request.description());
        if (!confirmed) {
            boolean schedulingInputsChanged = request.durationMinutes() != meeting.getDurationMinutes()
                    || !Objects.equals(request.roomId(), currentRoomId);
            meeting.setDurationMinutes(request.durationMinutes());
            meeting.setRoom(findActiveRoom(request.roomId()));
            if (schedulingInputsChanged) {
                invalidator.invalidate(meeting);
            }
        }

        List<Participant> all = participants.findByMeetingIdOrderByCreatedAtAsc(id);
        if (confirmed) {
            notifier.updated(meeting, otherInternalUserIds(all, actor));
        }
        return assembler.toResponse(meeting, all);
    }

    static List<UUID> otherInternalUserIds(List<Participant> all, AuthenticatedUser actor) {
        return all.stream()
                .map(Participant::getUser)
                .filter(Objects::nonNull)
                .map(User::getId)
                .filter(userId -> !userId.equals(actor.id()))
                .toList();
    }

    private Meeting find(UUID id) {
        return meetings.findById(id).orElseThrow(() -> new ResourceNotFoundException("Meeting not found"));
    }

    private Room findActiveRoom(UUID roomId) {
        if (roomId == null) {
            return null;
        }
        Room room = rooms.findById(roomId).orElseThrow(() -> new ResourceNotFoundException("Room not found"));
        if (!room.isActive()) {
            throw new BadRequestException("The room is not active");
        }
        return room;
    }
}
