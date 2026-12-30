package com.kairos.meeting;

import com.kairos.availability.BusySlot;
import com.kairos.availability.BusySlotRepository;
import com.kairos.availability.BusySlotType;
import com.kairos.availability.FreeIntervalService;
import com.kairos.availability.TimeInterval;
import com.kairos.common.exception.BadRequestException;
import com.kairos.common.exception.ConflictException;
import com.kairos.common.exception.ResourceNotFoundException;
import com.kairos.meeting.dto.AddParticipantsRequest;
import com.kairos.security.AuthenticatedUser;
import com.kairos.user.Role;
import com.kairos.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MeetingParticipantServiceTest {

    private static final Instant NOW = Instant.parse("2030-01-01T00:00:00Z");

    @Mock
    private MeetingRepository meetings;
    @Mock
    private ParticipantRepository participants;
    @Mock
    private ParticipantResolver resolver;
    @Mock
    private MeetingAccessPolicy access;
    @Mock
    private MeetingAssembler assembler;
    @Mock
    private BusySlotRepository busySlots;
    @Mock
    private FreeIntervalService freeIntervals;
    @Mock
    private MeetingNotifier notifier;
    @Mock
    private ProposalInvalidator invalidator;

    private MeetingParticipantService service;
    private User organizer;
    private User anna;

    @BeforeEach
    void setUp() {
        service = new MeetingParticipantService(meetings, participants, resolver, access, assembler,
                busySlots, freeIntervals, notifier, Clock.fixed(NOW, ZoneOffset.UTC), invalidator);
        organizer = user();
        anna = user();
    }

    @Test
    void addSkipsPeopleWhoAreAlreadyInvited() {
        Meeting meeting = meeting(MeetingStatus.DRAFT);
        User boris = user();
        Participant annaRow = Participant.builder().meeting(meeting).user(anna).build();
        Participant clientRow = Participant.builder().meeting(meeting).externalEmail("client@example.org").build();
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));
        when(participants.findByMeetingIdOrderByCreatedAtAsc(meeting.getId())).thenReturn(List.of(annaRow, clientRow));
        when(resolver.resolve(any(), any(), any())).thenReturn(new ParticipantResolver.Attendees(
                List.of(anna, boris), List.of("client@example.org", "new@example.org")));

        service.add(meeting.getId(), new AddParticipantsRequest(Set.of(anna.getId(), boris.getId()),
                Set.of("client@example.org", "new@example.org")), actor(organizer));

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Participant>> rows = ArgumentCaptor.forClass(List.class);
        verify(participants).saveAll(rows.capture());
        assertThat(rows.getValue()).hasSize(2);
        assertThat(rows.getValue().get(0).getUser()).isSameAs(boris);
        assertThat(rows.getValue().get(1).getExternalEmail()).isEqualTo("new@example.org");
    }

    @Test
    void addingOrRemovingParticipantsDropsStaleProposals() {
        Meeting meeting = meeting(MeetingStatus.PROPOSED);
        Participant row = participantRow(meeting, anna);
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));
        when(participants.findByMeetingIdOrderByCreatedAtAsc(meeting.getId())).thenReturn(List.of());
        when(participants.findById(row.getId())).thenReturn(Optional.of(row));
        when(resolver.resolve(any(), any(), any())).thenReturn(
                new ParticipantResolver.Attendees(List.of(anna), List.of()));

        service.add(meeting.getId(), new AddParticipantsRequest(Set.of(anna.getId()), null), actor(organizer));
        service.remove(meeting.getId(), row.getId(), actor(organizer));

        verify(invalidator, org.mockito.Mockito.times(2)).invalidate(meeting);
    }

    @Test
    void addingNobodyNewKeepsTheProposals() {
        Meeting meeting = meeting(MeetingStatus.PROPOSED);
        Participant existing = participantRow(meeting, anna);
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));
        when(participants.findByMeetingIdOrderByCreatedAtAsc(meeting.getId())).thenReturn(List.of(existing));
        when(resolver.resolve(any(), any(), any())).thenReturn(
                new ParticipantResolver.Attendees(List.of(anna), List.of()));

        service.add(meeting.getId(), new AddParticipantsRequest(Set.of(anna.getId()), null), actor(organizer));

        verify(invalidator, never()).invalidate(any());
    }

    @Test
    void addRejectsAnEmptyRequest() {
        Meeting meeting = meeting(MeetingStatus.DRAFT);
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));

        assertThatThrownBy(() -> service.add(meeting.getId(), new AddParticipantsRequest(Set.of(), null), actor(organizer)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void addIsRejectedOnceTheMeetingIsConfirmed() {
        Meeting meeting = meeting(MeetingStatus.CONFIRMED);
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));

        assertThatThrownBy(() -> service.add(meeting.getId(),
                new AddParticipantsRequest(Set.of(anna.getId()), null), actor(organizer)))
                .isInstanceOf(ConflictException.class);
        verify(participants, never()).saveAll(any());
    }

    @Test
    void addRejectsMoreThanFiftyParticipants() {
        Meeting meeting = meeting(MeetingStatus.DRAFT);
        List<Participant> existing = IntStream.range(0, 49)
                .mapToObj(i -> Participant.builder().meeting(meeting).user(user()).build()).toList();
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));
        when(participants.findByMeetingIdOrderByCreatedAtAsc(meeting.getId())).thenReturn(existing);
        when(resolver.resolve(any(), any(), any())).thenReturn(
                new ParticipantResolver.Attendees(List.of(user(), user()), List.of()));

        assertThatThrownBy(() -> service.add(meeting.getId(),
                new AddParticipantsRequest(Set.of(UUID.randomUUID()), null), actor(organizer)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void removeRejectsTheOrganizer() {
        Meeting meeting = meeting(MeetingStatus.DRAFT);
        Participant row = participantRow(meeting, organizer);
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));
        when(participants.findById(row.getId())).thenReturn(Optional.of(row));

        assertThatThrownBy(() -> service.remove(meeting.getId(), row.getId(), actor(organizer)))
                .isInstanceOf(BadRequestException.class);
        verify(participants, never()).delete(any());
    }

    @Test
    void removeRejectsAParticipantOfAnotherMeeting() {
        Meeting meeting = meeting(MeetingStatus.DRAFT);
        Participant foreign = participantRow(meeting(MeetingStatus.DRAFT), anna);
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));
        when(participants.findById(foreign.getId())).thenReturn(Optional.of(foreign));

        assertThatThrownBy(() -> service.remove(meeting.getId(), foreign.getId(), actor(organizer)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void removeDeletesTheParticipant() {
        Meeting meeting = meeting(MeetingStatus.DRAFT);
        Participant row = participantRow(meeting, anna);
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));
        when(participants.findById(row.getId())).thenReturn(Optional.of(row));

        service.remove(meeting.getId(), row.getId(), actor(organizer));

        verify(participants).delete(row);
    }

    @Test
    void decliningFreesTheCalendarAndTellsTheOrganizer() {
        Meeting meeting = meeting(MeetingStatus.CONFIRMED);
        Participant row = participantRow(meeting, anna);
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));
        when(participants.findByMeetingIdAndUserId(meeting.getId(), anna.getId())).thenReturn(Optional.of(row));

        service.respond(meeting.getId(), ParticipantStatus.DECLINED, actor(anna));

        assertThat(row.getStatus()).isEqualTo(ParticipantStatus.DECLINED);
        assertThat(row.getRespondedAt()).isEqualTo(NOW);
        verify(busySlots).deleteByMeetingIdAndUserId(meeting.getId(), anna.getId());
        verify(notifier).responded(meeting, anna, ParticipantStatus.DECLINED);
    }

    @Test
    void acceptingAfterDecliningNeedsFreeTimeAndRestoresTheSlot() {
        Meeting meeting = meeting(MeetingStatus.CONFIRMED);
        Participant row = participantRow(meeting, anna);
        row.setStatus(ParticipantStatus.DECLINED);
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));
        when(participants.findByMeetingIdAndUserId(meeting.getId(), anna.getId())).thenReturn(Optional.of(row));
        when(freeIntervals.commonFreeIntervals(any(), any(), any()))
                .thenReturn(List.of())
                .thenReturn(List.of(new TimeInterval(meeting.getStartTime(), meeting.getEndTime())));

        assertThatThrownBy(() -> service.respond(meeting.getId(), ParticipantStatus.ACCEPTED, actor(anna)))
                .isInstanceOf(ConflictException.class);
        assertThat(row.getStatus()).isEqualTo(ParticipantStatus.DECLINED);
        verify(busySlots, never()).save(any());

        service.respond(meeting.getId(), ParticipantStatus.ACCEPTED, actor(anna));

        assertThat(row.getStatus()).isEqualTo(ParticipantStatus.ACCEPTED);
        ArgumentCaptor<BusySlot> slot = ArgumentCaptor.forClass(BusySlot.class);
        verify(busySlots).save(slot.capture());
        assertThat(slot.getValue().getType()).isEqualTo(BusySlotType.MEETING);
        assertThat(slot.getValue().getUser()).isSameAs(anna);
        assertThat(slot.getValue().getMeeting()).isSameAs(meeting);
    }

    @Test
    void acceptingWhatIsAlreadyAcceptedDoesNothing() {
        Meeting meeting = meeting(MeetingStatus.CONFIRMED);
        Participant row = participantRow(meeting, anna);
        row.setStatus(ParticipantStatus.ACCEPTED);
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));
        when(participants.findByMeetingIdAndUserId(meeting.getId(), anna.getId())).thenReturn(Optional.of(row));

        service.respond(meeting.getId(), ParticipantStatus.ACCEPTED, actor(anna));

        verify(notifier, never()).responded(any(), any(), any());
    }

    @Test
    void respondRejectsPendingTheOrganizerAndUnconfirmedMeetings() {
        Meeting confirmed = meeting(MeetingStatus.CONFIRMED);
        Meeting draft = meeting(MeetingStatus.DRAFT);
        when(meetings.findById(confirmed.getId())).thenReturn(Optional.of(confirmed));
        when(meetings.findById(draft.getId())).thenReturn(Optional.of(draft));
        when(participants.findByMeetingIdAndUserId(eq(confirmed.getId()), any()))
                .thenReturn(Optional.of(participantRow(confirmed, organizer)));
        when(participants.findByMeetingIdAndUserId(eq(draft.getId()), any()))
                .thenReturn(Optional.of(participantRow(draft, anna)));

        assertThatThrownBy(() -> service.respond(confirmed.getId(), ParticipantStatus.PENDING, actor(anna)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.respond(confirmed.getId(), ParticipantStatus.ACCEPTED, actor(organizer)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.respond(draft.getId(), ParticipantStatus.ACCEPTED, actor(anna)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void respondHidesMeetingsOfWhichTheCallerIsNotAParticipant() {
        Meeting meeting = meeting(MeetingStatus.CONFIRMED);
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));
        when(participants.findByMeetingIdAndUserId(any(), any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.respond(meeting.getId(), ParticipantStatus.ACCEPTED, actor(user())))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private Participant participantRow(Meeting meeting, User user) {
        Participant row = Participant.builder().meeting(meeting).user(user).build();
        ReflectionTestUtils.setField(row, "id", UUID.randomUUID());
        return row;
    }

    private Meeting meeting(MeetingStatus status) {
        Meeting meeting = Meeting.builder().title("Sync").organizer(organizer).durationMinutes(60).status(status)
                .startTime(Instant.parse("2030-01-14T10:00:00Z")).endTime(Instant.parse("2030-01-14T11:00:00Z")).build();
        ReflectionTestUtils.setField(meeting, "id", UUID.randomUUID());
        return meeting;
    }

    private static AuthenticatedUser actor(User user) {
        return new AuthenticatedUser(user.getId(), user.getRole());
    }

    private static User user() {
        User user = User.builder().email(UUID.randomUUID() + "@example.com").passwordHash("x")
                .fullName("Test").role(Role.USER).build();
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        return user;
    }
}
