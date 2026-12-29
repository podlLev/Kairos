package com.kairos.meeting;

import com.kairos.availability.BusySlotRepository;
import com.kairos.availability.FreeIntervalService;
import com.kairos.availability.TimeInterval;
import com.kairos.common.exception.BadRequestException;
import com.kairos.common.exception.ConflictException;
import com.kairos.common.exception.ResourceNotFoundException;
import com.kairos.meeting.dto.AddParticipantsRequest;
import com.kairos.meeting.dto.MeetingResponse;
import com.kairos.security.AuthenticatedUser;
import com.kairos.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Who takes part in a meeting: the organizer edits the list, invited users answer the invitation. */
@Service
@RequiredArgsConstructor
public class MeetingParticipantService {

    private final MeetingRepository meetings;
    private final ParticipantRepository participants;
    private final ParticipantResolver resolver;
    private final MeetingAccessPolicy access;
    private final MeetingAssembler assembler;
    private final BusySlotRepository busySlots;
    private final FreeIntervalService freeIntervals;
    private final MeetingNotifier notifier;
    private final Clock clock;
    private final ProposalInvalidator invalidator;

    /** Adds registered users and external e-mails; people who are already invited are skipped. */
    @Transactional
    public MeetingResponse add(UUID meetingId, AddParticipantsRequest request, AuthenticatedUser actor) {
        Meeting meeting = find(meetingId);
        access.assertCanManage(meeting, actor);
        requireEditable(meeting);
        if (isEmpty(request.userIds()) && isEmpty(request.emails())) {
            throw new BadRequestException("Provide at least one user id or e-mail");
        }

        List<Participant> existing = participants.findByMeetingIdOrderByCreatedAtAsc(meetingId);
        ParticipantResolver.Attendees attendees = resolver.resolve(
                request.userIds(), request.emails(), meeting.getOrganizer().getId());

        Set<UUID> invitedUserIds = existing.stream()
                .map(Participant::getUser).filter(Objects::nonNull).map(User::getId)
                .collect(Collectors.toSet());
        Set<String> invitedEmails = existing.stream()
                .map(Participant::getExternalEmail).filter(Objects::nonNull)
                .collect(Collectors.toSet());
        List<User> newInternal = attendees.internal().stream()
                .filter(user -> !invitedUserIds.contains(user.getId())).toList();
        List<String> newExternal = attendees.external().stream()
                .filter(email -> !invitedEmails.contains(email)).toList();

        if (existing.size() + newInternal.size() + newExternal.size() > MeetingService.MAX_ATTENDEES) {
            throw new BadRequestException(
                    "A meeting can have at most " + MeetingService.MAX_ATTENDEES + " participants");
        }
        List<Participant> rows = new ArrayList<>();
        newInternal.forEach(user -> rows.add(Participant.builder().meeting(meeting).user(user).build()));
        newExternal.forEach(email -> rows.add(Participant.builder().meeting(meeting).externalEmail(email).build()));
        participants.saveAll(rows);
        if (!rows.isEmpty()) {
            invalidator.invalidate(meeting);
        }

        return assembler.toResponse(meeting, participants.findByMeetingIdOrderByCreatedAtAsc(meetingId));
    }

    @Transactional
    public void remove(UUID meetingId, UUID participantId, AuthenticatedUser actor) {
        Meeting meeting = find(meetingId);
        access.assertCanManage(meeting, actor);
        requireEditable(meeting);

        Participant participant = participants.findById(participantId)
                .filter(found -> found.getMeeting().getId().equals(meetingId))
                .orElseThrow(() -> new ResourceNotFoundException("Participant not found"));
        if (participant.getUser() != null && participant.getUser().getId().equals(meeting.getOrganizer().getId())) {
            throw new BadRequestException("The organizer cannot be removed from the meeting");
        }
        participants.delete(participant);
        invalidator.invalidate(meeting);
    }

    /**
     * A registered participant answers the invitation of a confirmed meeting. Declining frees their
     * calendar; accepting again after a decline is possible only if they are still free.
     */
    @Transactional
    public MeetingResponse respond(UUID meetingId, ParticipantStatus answer, AuthenticatedUser actor) {
        if (answer != ParticipantStatus.ACCEPTED && answer != ParticipantStatus.DECLINED) {
            throw new BadRequestException("The answer must be ACCEPTED or DECLINED");
        }
        Meeting meeting = find(meetingId);
        Participant me = participants.findByMeetingIdAndUserId(meetingId, actor.id())
                .orElseThrow(() -> new ResourceNotFoundException("Meeting not found"));
        if (MeetingAccessPolicy.isOrganizer(meeting, actor)) {
            throw new BadRequestException("The organizer cannot answer their own invitation");
        }
        if (meeting.getStatus() != MeetingStatus.CONFIRMED) {
            throw new ConflictException("Only a confirmed meeting can be answered");
        }

        if (me.getStatus() != answer) {
            if (answer == ParticipantStatus.DECLINED) {
                busySlots.deleteByMeetingIdAndUserId(meetingId, actor.id());
            } else if (me.getStatus() == ParticipantStatus.DECLINED) {
                requireStillFree(meeting, me.getUser());
                busySlots.save(MeetingBusySlots.forMeeting(meeting, me.getUser()));
            }
            me.setStatus(answer);
            me.setRespondedAt(clock.instant());
            notifier.responded(meeting, me.getUser(), answer);
        }
        return assembler.toResponse(meeting, participants.findByMeetingIdOrderByCreatedAtAsc(meetingId));
    }

    private void requireStillFree(Meeting meeting, User user) {
        List<TimeInterval> free = freeIntervals.commonFreeIntervals(
                Set.of(user.getId()),
                new TimeInterval(meeting.getStartTime(), meeting.getEndTime()),
                Duration.ofMinutes(meeting.getDurationMinutes()));
        if (free.isEmpty()) {
            throw new ConflictException("You are no longer free at the time of this meeting");
        }
    }

    private static void requireEditable(Meeting meeting) {
        if (meeting.getStatus() != MeetingStatus.DRAFT && meeting.getStatus() != MeetingStatus.PROPOSED) {
            throw new ConflictException("The participants of a confirmed or cancelled meeting cannot be changed");
        }
    }

    private static boolean isEmpty(Set<?> values) {
        return values == null || values.isEmpty();
    }

    private Meeting find(UUID id) {
        return meetings.findById(id).orElseThrow(() -> new ResourceNotFoundException("Meeting not found"));
    }
}
