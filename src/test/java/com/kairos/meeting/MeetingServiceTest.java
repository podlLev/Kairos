package com.kairos.meeting;

import com.kairos.common.exception.BadRequestException;
import com.kairos.common.exception.ConflictException;
import com.kairos.common.exception.ResourceNotFoundException;
import com.kairos.meeting.dto.CreateMeetingRequest;
import com.kairos.meeting.dto.UpdateMeetingRequest;
import com.kairos.room.Room;
import com.kairos.room.RoomRepository;
import com.kairos.security.AuthenticatedUser;
import com.kairos.user.Role;
import com.kairos.user.User;
import com.kairos.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MeetingServiceTest {

    @Mock
    private MeetingRepository meetings;
    @Mock
    private ParticipantRepository participants;
    @Mock
    private UserRepository users;
    @Mock
    private RoomRepository rooms;
    @Mock
    private ParticipantResolver resolver;
    @Mock
    private MeetingAccessPolicy access;
    @Mock
    private MeetingAssembler assembler;
    @Mock
    private MeetingNotifier notifier;
    @Mock
    private ProposalInvalidator invalidator;

    @InjectMocks
    private MeetingService service;

    @Test
    void createMakesTheOrganizerAnAcceptedParticipantAndInvitesTheRestAsPending() {
        User organizer = user();
        User anna = user();
        when(users.findById(organizer.getId())).thenReturn(Optional.of(organizer));
        when(resolver.resolve(any(), any(), any())).thenReturn(
                new ParticipantResolver.Attendees(List.of(anna), List.of("client@example.org")));
        when(meetings.save(any(Meeting.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.create(request(null), actor(organizer));

        ArgumentCaptor<Meeting> savedMeeting = ArgumentCaptor.forClass(Meeting.class);
        verify(meetings).save(savedMeeting.capture());
        assertThat(savedMeeting.getValue().getStatus()).isEqualTo(MeetingStatus.DRAFT);
        assertThat(savedMeeting.getValue().getOrganizer()).isSameAs(organizer);
        assertThat(savedMeeting.getValue().getTitle()).isEqualTo("Sprint review");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Participant>> rows = ArgumentCaptor.forClass(List.class);
        verify(participants).saveAll(rows.capture());
        assertThat(rows.getValue()).hasSize(3);
        assertThat(rows.getValue().get(0).getUser()).isSameAs(organizer);
        assertThat(rows.getValue().get(0).getStatus()).isEqualTo(ParticipantStatus.ACCEPTED);
        assertThat(rows.getValue().get(1).getStatus()).isEqualTo(ParticipantStatus.PENDING);
        assertThat(rows.getValue().get(2).getExternalEmail()).isEqualTo("client@example.org");
    }

    @Test
    void createRejectsMoreThanFiftyAttendees() {
        User organizer = user();
        List<User> many = IntStream.range(0, 50).mapToObj(i -> user()).toList();
        when(users.findById(organizer.getId())).thenReturn(Optional.of(organizer));
        when(resolver.resolve(any(), any(), any())).thenReturn(new ParticipantResolver.Attendees(many, List.of()));

        assertThatThrownBy(() -> service.create(request(null), actor(organizer)))
                .isInstanceOf(BadRequestException.class);
        verify(meetings, never()).save(any());
    }

    @Test
    void createRejectsAnUnknownOrInactiveRoom() {
        User organizer = user();
        UUID unknownRoom = UUID.randomUUID();
        Room inactive = room(false);
        when(users.findById(organizer.getId())).thenReturn(Optional.of(organizer));
        when(resolver.resolve(any(), any(), any())).thenReturn(new ParticipantResolver.Attendees(List.of(), List.of()));
        when(rooms.findById(unknownRoom)).thenReturn(Optional.empty());
        when(rooms.findById(inactive.getId())).thenReturn(Optional.of(inactive));

        assertThatThrownBy(() -> service.create(request(unknownRoom), actor(organizer)))
                .isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> service.create(request(inactive.getId()), actor(organizer)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void updateChangesAllFieldsOfADraft() {
        User organizer = user();
        Meeting meeting = meeting(organizer, MeetingStatus.DRAFT);
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));
        when(participants.findByMeetingIdOrderByCreatedAtAsc(meeting.getId())).thenReturn(List.of());

        service.update(meeting.getId(), new UpdateMeetingRequest(" New title ", "text", 90, null), actor(organizer));

        assertThat(meeting.getTitle()).isEqualTo("New title");
        assertThat(meeting.getDescription()).isEqualTo("text");
        assertThat(meeting.getDurationMinutes()).isEqualTo(90);
        verify(notifier, never()).updated(any(), anyCollection());
    }

    @Test
    void changingTheDurationOfADraftDropsStaleProposals() {
        User organizer = user();
        Meeting meeting = meeting(organizer, MeetingStatus.PROPOSED);
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));
        when(participants.findByMeetingIdOrderByCreatedAtAsc(meeting.getId())).thenReturn(List.of());

        service.update(meeting.getId(), new UpdateMeetingRequest("T", null, 90, null), actor(organizer));

        verify(invalidator).invalidate(meeting);
    }

    @Test
    void changingOnlyTheTitleKeepsTheProposals() {
        User organizer = user();
        Meeting meeting = meeting(organizer, MeetingStatus.PROPOSED);
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));
        when(participants.findByMeetingIdOrderByCreatedAtAsc(meeting.getId())).thenReturn(List.of());

        service.update(meeting.getId(), new UpdateMeetingRequest("Another title", null, 60, null), actor(organizer));

        verify(invalidator, never()).invalidate(any());
    }

    @Test
    void updateOfAConfirmedMeetingChangesOnlyTextAndNotifiesTheOthers() {
        User organizer = user();
        User anna = user();
        Meeting meeting = meeting(organizer, MeetingStatus.CONFIRMED);
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));
        when(participants.findByMeetingIdOrderByCreatedAtAsc(meeting.getId())).thenReturn(List.of(
                Participant.builder().meeting(meeting).user(organizer).build(),
                Participant.builder().meeting(meeting).user(anna).build(),
                Participant.builder().meeting(meeting).externalEmail("client@example.org").build()));

        service.update(meeting.getId(), new UpdateMeetingRequest("Renamed", "d", 60, null), actor(organizer));

        assertThat(meeting.getTitle()).isEqualTo("Renamed");
        verify(notifier).updated(meeting, List.of(anna.getId()));
    }

    @Test
    void updateOfAConfirmedMeetingRejectsADifferentDuration() {
        User organizer = user();
        Meeting meeting = meeting(organizer, MeetingStatus.CONFIRMED);
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));

        assertThatThrownBy(() -> service.update(
                meeting.getId(), new UpdateMeetingRequest("T", null, 120, null), actor(organizer)))
                .isInstanceOf(BadRequestException.class);
        assertThat(meeting.getDurationMinutes()).isEqualTo(60);
    }

    @Test
    void updateOfACancelledMeetingIsRejected() {
        User organizer = user();
        Meeting meeting = meeting(organizer, MeetingStatus.CANCELLED);
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));

        assertThatThrownBy(() -> service.update(
                meeting.getId(), new UpdateMeetingRequest("T", null, 60, null), actor(organizer)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void updateIsDeniedWhenThePolicySaysSo() {
        User stranger = user();
        Meeting meeting = meeting(user(), MeetingStatus.DRAFT);
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));
        org.mockito.Mockito.doThrow(new AccessDeniedException("no")).when(access).assertCanManage(any(), any());

        assertThatThrownBy(() -> service.update(
                meeting.getId(), new UpdateMeetingRequest("T", null, 60, null), actor(stranger)))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(meeting.getTitle()).isEqualTo("Sprint review");
    }

    @Test
    void getRejectsAnUnknownMeeting() {
        UUID id = UUID.randomUUID();
        when(meetings.findById(id)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(id, actor(user()))).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void otherInternalUserIdsSkipsTheActorAndExternalParticipants() {
        User organizer = user();
        User anna = user();
        Meeting meeting = meeting(organizer, MeetingStatus.CONFIRMED);
        List<Participant> all = List.of(
                Participant.builder().meeting(meeting).user(organizer).build(),
                Participant.builder().meeting(meeting).user(anna).build(),
                Participant.builder().meeting(meeting).externalEmail("x@example.org").build());

        Set<UUID> ids = MeetingService.otherInternalUserIds(all, actor(organizer)).stream().collect(Collectors.toSet());

        assertThat(ids).containsExactly(anna.getId());
    }

    private static CreateMeetingRequest request(UUID roomId) {
        return new CreateMeetingRequest(" Sprint review ", "desc", 60, roomId, null, null);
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

    private static Room room(boolean active) {
        Room room = Room.builder().name("R").capacity(10).active(active).build();
        ReflectionTestUtils.setField(room, "id", UUID.randomUUID());
        return room;
    }

    private static Meeting meeting(User organizer, MeetingStatus status) {
        Meeting meeting = Meeting.builder().title("Sprint review").organizer(organizer).durationMinutes(60)
                .status(status).startTime(Instant.parse("2030-01-14T10:00:00Z"))
                .endTime(Instant.parse("2030-01-14T11:00:00Z")).build();
        ReflectionTestUtils.setField(meeting, "id", UUID.randomUUID());
        return meeting;
    }
}
