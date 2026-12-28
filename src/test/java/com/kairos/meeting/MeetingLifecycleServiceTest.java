package com.kairos.meeting;

import com.kairos.availability.BusySlot;
import com.kairos.availability.BusySlotRepository;
import com.kairos.availability.BusySlotType;
import com.kairos.availability.FreeIntervalService;
import com.kairos.availability.TimeInterval;
import com.kairos.common.exception.BadRequestException;
import com.kairos.common.exception.ConflictException;
import com.kairos.meeting.dto.ConfirmMeetingRequest;
import com.kairos.room.Room;
import com.kairos.room.RoomRepository;
import com.kairos.security.AuthenticatedUser;
import com.kairos.user.Role;
import com.kairos.user.User;
import com.kairos.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class MeetingLifecycleServiceTest {

    private static final Instant NOW = Instant.parse("2030-01-01T00:00:00Z");
    private static final Instant START = Instant.parse("2030-01-14T10:00:00Z");
    private static final Instant END = Instant.parse("2030-01-14T11:00:00Z");

    @Mock
    private MeetingRepository meetings;
    @Mock
    private ParticipantRepository participants;
    @Mock
    private UserRepository users;
    @Mock
    private RoomRepository rooms;
    @Mock
    private BusySlotRepository busySlots;
    @Mock
    private FreeIntervalService freeIntervals;
    @Mock
    private MeetingAccessPolicy access;
    @Mock
    private MeetingAssembler assembler;
    @Mock
    private MeetingNotifier notifier;

    private MeetingLifecycleService service;
    private User organizer;
    private User anna;

    @BeforeEach
    void setUp() {
        service = new MeetingLifecycleService(meetings, participants, users, rooms, busySlots, freeIntervals,
                access, assembler, notifier, Clock.fixed(NOW, ZoneOffset.UTC));
        organizer = user();
        anna = user();
        when(freeIntervals.commonFreeIntervals(any(), any(), any()))
                .thenReturn(List.of(new TimeInterval(START, END)));
    }

    @Test
    void confirmSetsTimeAndStatusBlocksCalendarsAndInvitesTheOthers() {
        Meeting meeting = meeting(MeetingStatus.DRAFT, null);
        stubParticipants(meeting, List.of(organizer, anna), "client@example.org");

        service.confirm(meeting.getId(), new ConfirmMeetingRequest(START), actor(organizer));

        assertThat(meeting.getStatus()).isEqualTo(MeetingStatus.CONFIRMED);
        assertThat(meeting.getStartTime()).isEqualTo(START);
        assertThat(meeting.getEndTime()).isEqualTo(END);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<BusySlot>> slots = ArgumentCaptor.forClass(List.class);
        verify(busySlots).saveAll(slots.capture());
        assertThat(slots.getValue()).hasSize(2);
        assertThat(slots.getValue()).allSatisfy(slot -> {
            assertThat(slot.getType()).isEqualTo(BusySlotType.MEETING);
            assertThat(slot.getMeeting()).isSameAs(meeting);
            assertThat(slot.getStartTime()).isEqualTo(START);
            assertThat(slot.getEndTime()).isEqualTo(END);
        });
        verify(users).lockAllByIdOrderById(anyCollection());
        verify(notifier).invited(meeting, List.of(anna.getId()));
    }

    @Test
    void confirmChecksTheExactWindowOfAllInternalParticipants() {
        Meeting meeting = meeting(MeetingStatus.DRAFT, null);
        stubParticipants(meeting, List.of(organizer, anna));

        service.confirm(meeting.getId(), new ConfirmMeetingRequest(START), actor(organizer));

        verify(freeIntervals).commonFreeIntervals(
                java.util.Set.of(organizer.getId(), anna.getId()), new TimeInterval(START, END), Duration.ofMinutes(60));
    }

    @Test
    void confirmFailsWhenSomeoneIsBusy() {
        Meeting meeting = meeting(MeetingStatus.DRAFT, null);
        stubParticipants(meeting, List.of(organizer, anna));
        when(freeIntervals.commonFreeIntervals(any(), any(), any())).thenReturn(List.of());

        assertThatThrownBy(() -> service.confirm(meeting.getId(), new ConfirmMeetingRequest(START), actor(organizer)))
                .isInstanceOf(ConflictException.class);
        assertThat(meeting.getStatus()).isEqualTo(MeetingStatus.DRAFT);
        assertThat(meeting.getStartTime()).isNull();
        verify(busySlots, never()).saveAll(any());
        verify(notifier, never()).invited(any(), anyCollection());
    }

    @Test
    void confirmRejectsAStartInThePast() {
        Meeting meeting = meeting(MeetingStatus.DRAFT, null);
        stubParticipants(meeting, List.of(organizer, anna));

        assertThatThrownBy(() -> service.confirm(
                meeting.getId(), new ConfirmMeetingRequest(NOW.minusSeconds(60)), actor(organizer)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void confirmRejectsAMeetingWithoutOtherParticipants() {
        Meeting meeting = meeting(MeetingStatus.DRAFT, null);
        stubParticipants(meeting, List.of(organizer));

        assertThatThrownBy(() -> service.confirm(meeting.getId(), new ConfirmMeetingRequest(START), actor(organizer)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void confirmRejectsMeetingsThatAreNotDraftOrProposed() {
        Meeting confirmed = meeting(MeetingStatus.CONFIRMED, null);
        Meeting cancelled = meeting(MeetingStatus.CANCELLED, null);

        assertThatThrownBy(() -> service.confirm(confirmed.getId(), new ConfirmMeetingRequest(START), actor(organizer)))
                .isInstanceOf(ConflictException.class);
        assertThatThrownBy(() -> service.confirm(cancelled.getId(), new ConfirmMeetingRequest(START), actor(organizer)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void confirmRejectsARoomThatIsTooSmallOrInactive() {
        Room small = room(1, true);
        Meeting tooBig = meeting(MeetingStatus.DRAFT, small);
        stubParticipants(tooBig, List.of(organizer, anna));
        Room inactive = room(10, false);
        Meeting inactiveRoom = meeting(MeetingStatus.DRAFT, inactive);
        stubParticipants(inactiveRoom, List.of(organizer, anna));

        assertThatThrownBy(() -> service.confirm(tooBig.getId(), new ConfirmMeetingRequest(START), actor(organizer)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.confirm(inactiveRoom.getId(), new ConfirmMeetingRequest(START), actor(organizer)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void confirmRejectsARoomThatIsAlreadyBooked() {
        Room room = room(10, true);
        Meeting meeting = meeting(MeetingStatus.DRAFT, room);
        stubParticipants(meeting, List.of(organizer, anna));
        when(meetings.existsConfirmedInRoom(room.getId(), START, END)).thenReturn(true);

        assertThatThrownBy(() -> service.confirm(meeting.getId(), new ConfirmMeetingRequest(START), actor(organizer)))
                .isInstanceOf(ConflictException.class);
        assertThat(meeting.getStatus()).isEqualTo(MeetingStatus.DRAFT);
    }

    @Test
    void confirmCountsExternalParticipantsAgainstTheRoomCapacity() {
        Room room = room(2, true);
        Meeting meeting = meeting(MeetingStatus.DRAFT, room);
        stubParticipants(meeting, List.of(organizer, anna), "client@example.org");

        assertThatThrownBy(() -> service.confirm(meeting.getId(), new ConfirmMeetingRequest(START), actor(organizer)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void confirmIsDeniedWhenThePolicySaysSo() {
        Meeting meeting = meeting(MeetingStatus.DRAFT, null);
        stubParticipants(meeting, List.of(organizer, anna));
        doThrow(new AccessDeniedException("no")).when(access).assertCanManage(any(), any());

        assertThatThrownBy(() -> service.confirm(meeting.getId(), new ConfirmMeetingRequest(START), actor(anna)))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(meeting.getStatus()).isEqualTo(MeetingStatus.DRAFT);
    }

    @Test
    void cancellingAConfirmedMeetingFreesCalendarsAndNotifiesTheOthers() {
        Meeting meeting = meeting(MeetingStatus.CONFIRMED, null);
        stubParticipants(meeting, List.of(organizer, anna));

        service.cancel(meeting.getId(), actor(organizer));

        assertThat(meeting.getStatus()).isEqualTo(MeetingStatus.CANCELLED);
        verify(busySlots).deleteByMeetingId(meeting.getId());
        verify(notifier).cancelled(meeting, List.of(anna.getId()));
    }

    @Test
    void cancellingAnUnconfirmedMeetingNotifiesNobody() {
        Meeting meeting = meeting(MeetingStatus.DRAFT, null);
        stubParticipants(meeting, List.of(organizer, anna));

        service.cancel(meeting.getId(), actor(organizer));

        assertThat(meeting.getStatus()).isEqualTo(MeetingStatus.CANCELLED);
        verify(busySlots, never()).deleteByMeetingId(any());
        verify(notifier, never()).cancelled(any(), anyCollection());
    }

    @Test
    void cancellingTwiceIsRejected() {
        Meeting meeting = meeting(MeetingStatus.CANCELLED, null);

        assertThatThrownBy(() -> service.cancel(meeting.getId(), actor(organizer)))
                .isInstanceOf(ConflictException.class);
    }

    private void stubParticipants(Meeting meeting, List<User> internal, String... externalEmails) {
        List<Participant> rows = new java.util.ArrayList<>();
        internal.forEach(user -> rows.add(Participant.builder().meeting(meeting).user(user).build()));
        for (String email : externalEmails) {
            rows.add(Participant.builder().meeting(meeting).externalEmail(email).build());
        }
        when(participants.findByMeetingIdOrderByCreatedAtAsc(meeting.getId())).thenReturn(rows);
    }

    private Meeting meeting(MeetingStatus status, Room room) {
        Meeting meeting = Meeting.builder().title("Sync").organizer(organizer).room(room)
                .durationMinutes(60).status(status).build();
        ReflectionTestUtils.setField(meeting, "id", UUID.randomUUID());
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));
        if (room != null) {
            when(rooms.findByIdForUpdate(room.getId())).thenReturn(Optional.of(room));
        }
        return meeting;
    }

    private static Room room(int capacity, boolean active) {
        Room room = Room.builder().name("R-" + UUID.randomUUID()).capacity(capacity).active(active).build();
        ReflectionTestUtils.setField(room, "id", UUID.randomUUID());
        return room;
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
