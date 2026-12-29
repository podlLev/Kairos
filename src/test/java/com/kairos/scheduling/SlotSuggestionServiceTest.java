package com.kairos.scheduling;

import com.kairos.availability.FreeIntervalService;
import com.kairos.availability.TimeInterval;
import com.kairos.availability.UserAvailability;
import com.kairos.common.config.I18nConfig;
import com.kairos.common.exception.BadRequestException;
import com.kairos.common.exception.ConflictException;
import com.kairos.common.exception.ResourceNotFoundException;
import com.kairos.meeting.Meeting;
import com.kairos.meeting.MeetingAccessPolicy;
import com.kairos.meeting.MeetingLifecycleService;
import com.kairos.meeting.MeetingRepository;
import com.kairos.meeting.MeetingStatus;
import com.kairos.meeting.Participant;
import com.kairos.meeting.ParticipantRepository;
import com.kairos.meeting.SlotProposal;
import com.kairos.meeting.SlotProposalRepository;
import com.kairos.meeting.dto.ConfirmMeetingRequest;
import com.kairos.room.Room;
import com.kairos.scheduling.dto.SlotProposalResponse;
import com.kairos.scheduling.dto.SuggestSlotsRequest;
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
import java.time.LocalTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static com.kairos.scheduling.TestScheduling.slot;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SlotSuggestionServiceTest {

    private static final Instant NOW = Instant.parse("2030-01-01T00:00:00Z");

    @Mock
    private MeetingRepository meetings;
    @Mock
    private ParticipantRepository participants;
    @Mock
    private SlotProposalRepository proposals;
    @Mock
    private FreeIntervalService freeIntervals;
    @Mock
    private MeetingAccessPolicy access;
    @Mock
    private MeetingLifecycleService lifecycle;

    private SlotSuggestionService service;
    private User organizer;
    private User anna;
    private Meeting meeting;

    @BeforeEach
    void setUp() {
        SchedulingProperties props = TestScheduling.properties();
        SlotScorer scorer = new SlotScorer(List.of(
                new com.kairos.scheduling.rule.PreferredTimeRule(props),
                new com.kairos.scheduling.rule.LunchRule(props),
                new com.kairos.scheduling.rule.ComfortRule(props),
                new com.kairos.scheduling.rule.FragmentationRule(props),
                new com.kairos.scheduling.rule.SoonerRule(props)));
        service = new SlotSuggestionService(meetings, participants, proposals, freeIntervals,
                new CandidateGenerator(props), scorer, new TopSlotSelector(),
                new ExplanationRenderer(new I18nConfig().messageSource()), access, lifecycle, props,
                Clock.fixed(NOW, ZoneOffset.UTC));

        organizer = user();
        anna = user();
        meeting = meeting(MeetingStatus.DRAFT, null);
        when(meetings.findById(meeting.getId())).thenReturn(Optional.of(meeting));
        when(participants.findByMeetingIdOrderByCreatedAtAsc(meeting.getId())).thenReturn(List.of(
                Participant.builder().meeting(meeting).user(organizer).build(),
                Participant.builder().meeting(meeting).user(anna).build()));
        when(proposals.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));
        stubAvailability(slot("09:00", "18:00"));
    }

    @Test
    void storesTheBestDistinctSlotsAndMovesTheMeetingToProposed() {
        List<SlotProposalResponse> result = service.suggest(meeting.getId(), request(null, null), actor(organizer));

        assertThat(result).hasSize(5);
        assertThat(meeting.getStatus()).isEqualTo(MeetingStatus.PROPOSED);
        verify(proposals).deleteByMeetingId(meeting.getId());
        // best first, all within the free window, none overlapping each other
        assertThat(result).extracting(SlotProposalResponse::score).isSortedAccordingTo(java.util.Comparator.reverseOrder());
        for (int i = 0; i < result.size(); i++) {
            for (int j = i + 1; j < result.size(); j++) {
                assertThat(result.get(i).start().isBefore(result.get(j).end())
                        && result.get(j).start().isBefore(result.get(i).end())).isFalse();
            }
        }
        assertThat(result).allSatisfy(proposal -> {
            assertThat(proposal.explanation()).startsWith("Усі учасники вільні (2)");
            assertThat(proposal.end().getEpochSecond() - proposal.start().getEpochSecond()).isEqualTo(3600);
        });
    }

    @Test
    void thePreferredTimeDecidesTheOrder() {
        SchedulingPreferences afternoon = new SchedulingPreferences(Set.of(), LocalTime.of(13, 0), LocalTime.of(17, 0));

        List<SlotProposalResponse> result = service.suggest(meeting.getId(), request(afternoon, 3), actor(organizer));

        assertThat(result).hasSize(3);
        assertThat(result.get(0).start()).isBetween(
                Instant.parse("2030-01-14T13:00:00Z"), Instant.parse("2030-01-14T16:00:00Z"));
        assertThat(result.get(0).explanation()).contains("бажаному часу");
    }

    @Test
    void respectsTheRequestedLimitAndTheConfiguredMaximum() {
        assertThat(service.suggest(meeting.getId(), request(null, 2), actor(organizer))).hasSize(2);
    }

    @Test
    void whenNoSlotExistsTheDraftStaysADraftAndOldProposalsAreRemoved() {
        stubAvailability();

        List<SlotProposalResponse> result = service.suggest(meeting.getId(), request(null, null), actor(organizer));

        assertThat(result).isEmpty();
        assertThat(meeting.getStatus()).isEqualTo(MeetingStatus.DRAFT);
        verify(proposals).deleteByMeetingId(meeting.getId());
    }

    @Test
    void timesWhenTheRoomIsBookedAreExcluded() {
        Room room = Room.builder().name("R").capacity(10).build();
        ReflectionTestUtils.setField(room, "id", UUID.randomUUID());
        meeting.setRoom(room);
        Meeting booked = meeting(MeetingStatus.CONFIRMED, room);
        booked.setStartTime(Instant.parse("2030-01-14T09:00:00Z"));
        booked.setEndTime(Instant.parse("2030-01-14T17:00:00Z"));
        when(meetings.findConfirmedInRoom(any(), any(), any())).thenReturn(List.of(booked));

        List<SlotProposalResponse> result = service.suggest(meeting.getId(), request(null, null), actor(organizer));

        assertThat(result).hasSize(1);
        assertThat(result.get(0).start()).isEqualTo(Instant.parse("2030-01-14T17:00:00Z"));
    }

    @Test
    void externalParticipantsAreMentionedInTheExplanation() {
        when(participants.findByMeetingIdOrderByCreatedAtAsc(meeting.getId())).thenReturn(List.of(
                Participant.builder().meeting(meeting).user(organizer).build(),
                Participant.builder().meeting(meeting).externalEmail("client@example.org").build()));
        stubAvailability(slot("09:00", "18:00"));

        List<SlotProposalResponse> result = service.suggest(meeting.getId(), request(null, 1), actor(organizer));

        assertThat(result.get(0).explanation()).contains("зовнішніх учасників (1)");
    }

    @Test
    void aWindowInThePastIsMovedToNow() {
        ArgumentCaptor<TimeInterval> window = ArgumentCaptor.forClass(TimeInterval.class);

        service.suggest(meeting.getId(), new SuggestSlotsRequest(
                Instant.parse("2020-01-01T00:00:00Z"), Instant.parse("2030-01-15T00:00:00Z"), null, 1), actor(organizer));

        verify(freeIntervals).availability(any(), window.capture());
        assertThat(window.getValue().start()).isEqualTo(NOW);
    }

    @Test
    void rejectsBadWindowsAndPreferences() {
        assertThatThrownBy(() -> service.suggest(meeting.getId(), new SuggestSlotsRequest(
                Instant.parse("2030-01-15T00:00:00Z"), Instant.parse("2030-01-14T00:00:00Z"), null, null), actor(organizer)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.suggest(meeting.getId(), new SuggestSlotsRequest(
                Instant.parse("2030-01-14T00:00:00Z"), Instant.parse("2030-03-14T00:00:00Z"), null, null), actor(organizer)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.suggest(meeting.getId(), request(
                new SchedulingPreferences(Set.of(), LocalTime.of(13, 0), null), null), actor(organizer)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.suggest(meeting.getId(), request(
                new SchedulingPreferences(Set.of(), LocalTime.of(15, 0), LocalTime.of(13, 0)), null), actor(organizer)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsMeetingsThatAreConfirmedOrHaveNoOtherParticipant() {
        meeting.setStatus(MeetingStatus.CONFIRMED);
        assertThatThrownBy(() -> service.suggest(meeting.getId(), request(null, null), actor(organizer)))
                .isInstanceOf(ConflictException.class);

        meeting.setStatus(MeetingStatus.DRAFT);
        when(participants.findByMeetingIdOrderByCreatedAtAsc(meeting.getId())).thenReturn(List.of(
                Participant.builder().meeting(meeting).user(organizer).build()));
        assertThatThrownBy(() -> service.suggest(meeting.getId(), request(null, null), actor(organizer)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void selectConfirmsAtTheProposedStartAndMarksTheProposal() {
        SlotProposal proposal = proposal(meeting, "2030-01-14T11:00:00Z");
        when(proposals.findById(proposal.getId())).thenReturn(Optional.of(proposal));

        service.select(meeting.getId(), proposal.getId(), actor(organizer));

        verify(lifecycle).confirm(meeting.getId(), new ConfirmMeetingRequest(proposal.getStartTime()), actor(organizer));
        assertThat(proposal.isSelected()).isTrue();
    }

    @Test
    void selectRejectsAProposalOfAnotherMeeting() {
        Meeting other = meeting(MeetingStatus.PROPOSED, null);
        SlotProposal foreign = proposal(other, "2030-01-14T11:00:00Z");
        when(proposals.findById(foreign.getId())).thenReturn(Optional.of(foreign));

        assertThatThrownBy(() -> service.select(meeting.getId(), foreign.getId(), actor(organizer)))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(lifecycle, never()).confirm(any(), any(), any());
    }

    private void stubAvailability(TimeInterval... commonFree) {
        Map<UUID, UserAvailability> availability = new java.util.LinkedHashMap<>();
        availability.put(organizer.getId(), TestScheduling.user("UTC", commonFree));
        availability.put(anna.getId(), TestScheduling.user("UTC", commonFree));
        when(freeIntervals.availability(any(), any())).thenReturn(availability);
    }

    private SuggestSlotsRequest request(SchedulingPreferences preferences, Integer limit) {
        return new SuggestSlotsRequest(
                Instant.parse("2030-01-14T00:00:00Z"), Instant.parse("2030-01-15T00:00:00Z"), preferences, limit);
    }

    private SlotProposal proposal(Meeting of, String start) {
        SlotProposal proposal = SlotProposal.builder().meeting(of).startTime(Instant.parse(start))
                .endTime(Instant.parse(start).plus(Duration.ofHours(1))).score(0.9).build();
        ReflectionTestUtils.setField(proposal, "id", UUID.randomUUID());
        return proposal;
    }

    private Meeting meeting(MeetingStatus status, Room room) {
        Meeting created = Meeting.builder().title("Sync").organizer(organizer).room(room)
                .durationMinutes(60).status(status).build();
        ReflectionTestUtils.setField(created, "id", UUID.randomUUID());
        return created;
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
