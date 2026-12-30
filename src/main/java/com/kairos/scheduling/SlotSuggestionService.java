package com.kairos.scheduling;

import com.kairos.availability.FreeIntervalService;
import com.kairos.availability.Intervals;
import com.kairos.availability.TimeInterval;
import com.kairos.availability.UserAvailability;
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
import com.kairos.meeting.dto.MeetingResponse;
import com.kairos.scheduling.dto.SlotProposalResponse;
import com.kairos.scheduling.dto.SuggestSlotsRequest;
import com.kairos.security.AuthenticatedUser;
import com.kairos.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * The scheduling facade: finds the best slots for a draft meeting.
 *
 * <ol>
 *   <li>common free intervals of all registered participants (working hours minus busy slots);</li>
 *   <li>minus the times the room is already booked;</li>
 *   <li>candidate slots on a 15-minute grid;</li>
 *   <li>every candidate scored by the {@link ScoringRule}s;</li>
 *   <li>the top few distinct slots stored as proposals, each with an explanation.</li>
 * </ol>
 */
@Service
@RequiredArgsConstructor
public class SlotSuggestionService {

    private static final Duration MAX_WINDOW = Duration.ofDays(31);

    private final MeetingRepository meetings;
    private final ParticipantRepository participants;
    private final SlotProposalRepository proposals;
    private final FreeIntervalService freeIntervals;
    private final CandidateGenerator generator;
    private final SlotScorer scorer;
    private final TopSlotSelector selector;
    private final ExplanationRenderer explanations;
    private final MeetingAccessPolicy access;
    private final MeetingLifecycleService lifecycle;
    private final SchedulingProperties properties;
    private final Clock clock;

    @Transactional
    public List<SlotProposalResponse> suggest(UUID meetingId, SuggestSlotsRequest request, AuthenticatedUser actor) {
        Meeting meeting = find(meetingId);
        access.assertCanManage(meeting, actor);
        if (meeting.getStatus() != MeetingStatus.DRAFT && meeting.getStatus() != MeetingStatus.PROPOSED) {
            throw new ConflictException("Slots can be suggested only for a draft or proposed meeting");
        }
        SchedulingPreferences preferences = validated(request.preferences());
        TimeInterval window = searchWindow(request);

        List<Participant> all = participants.findByMeetingIdOrderByCreatedAtAsc(meetingId);
        if (all.size() < 2) {
            throw new BadRequestException("Add at least one participant before looking for a time");
        }
        Set<UUID> internalIds = all.stream()
                .map(Participant::getUser).filter(Objects::nonNull).map(User::getId)
                .collect(Collectors.toSet());
        int external = all.size() - internalIds.size();
        Duration duration = Duration.ofMinutes(meeting.getDurationMinutes());

        Map<UUID, UserAvailability> availability = freeIntervals.availability(internalIds, window);
        List<TimeInterval> common = Intervals.atLeast(Intervals.intersectAll(
                availability.values().stream().map(UserAvailability::free).toList()), duration);
        common = Intervals.atLeast(withoutRoomBookings(meeting, common, window), duration);

        ScoringContext context = new ScoringContext(
                availability, window, ZoneId.of(meeting.getOrganizer().getTimeZone()), preferences);
        List<ScoredSlot> best = selector.select(
                generator.generate(common, duration).stream().map(slot -> scorer.score(slot, context)).toList(),
                limit(request.limit()));

        Locale locale = Locale.forLanguageTag(meeting.getOrganizer().getLocale());
        proposals.deleteByMeetingId(meetingId);
        List<SlotProposal> saved = proposals.saveAll(best.stream()
                .map(slot -> SlotProposal.builder()
                        .meeting(meeting)
                        .startTime(slot.slot().start())
                        .endTime(slot.slot().end())
                        .score(slot.score())
                        .explanation(explanations.render(slot.reasons(), internalIds.size(), external, locale))
                        .build())
                .toList());
        meeting.setStatus(saved.isEmpty() ? MeetingStatus.DRAFT : MeetingStatus.PROPOSED);
        return saved.stream().map(SlotSuggestionService::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<SlotProposalResponse> proposals(UUID meetingId, AuthenticatedUser actor) {
        Meeting meeting = find(meetingId);
        access.assertCanView(meeting, actor);
        return proposals.findByMeetingIdOrderByScoreDescStartTimeAsc(meetingId).stream()
                .map(SlotSuggestionService::toResponse)
                .toList();
    }

    /** Confirms the meeting at the proposed time. The free-time check is repeated: calendars may have changed. */
    @Transactional
    public MeetingResponse select(UUID meetingId, UUID proposalId, AuthenticatedUser actor) {
        Meeting meeting = find(meetingId);
        access.assertCanManage(meeting, actor);
        SlotProposal proposal = proposals.findById(proposalId)
                .filter(found -> found.getMeeting().getId().equals(meetingId))
                .orElseThrow(() -> new ResourceNotFoundException("Proposal not found"));

        MeetingResponse confirmed = lifecycle.confirm(meetingId, new ConfirmMeetingRequest(proposal.getStartTime()), actor);
        proposal.setSelected(true);
        return confirmed;
    }

    private TimeInterval searchWindow(SuggestSlotsRequest request) {
        Instant now = clock.instant();
        Instant from = request.from().isAfter(now) ? request.from() : now;
        if (!request.to().isAfter(from)) {
            throw new BadRequestException("The search window must end after its start and after the current moment");
        }
        if (Duration.between(from, request.to()).compareTo(MAX_WINDOW) > 0) {
            throw new BadRequestException("The search window must not exceed " + MAX_WINDOW.toDays() + " days");
        }
        return new TimeInterval(from, request.to());
    }

    private static SchedulingPreferences validated(SchedulingPreferences preferences) {
        if (preferences == null) {
            return SchedulingPreferences.none();
        }
        boolean oneTimeGiven = (preferences.preferredFrom() == null) != (preferences.preferredTo() == null);
        if (oneTimeGiven) {
            throw new BadRequestException("Give both preferredFrom and preferredTo, or neither");
        }
        if (preferences.hasTimeRange() && !preferences.preferredTo().isAfter(preferences.preferredFrom())) {
            throw new BadRequestException("preferredTo must be after preferredFrom");
        }
        return preferences;
    }

    private List<TimeInterval> withoutRoomBookings(Meeting meeting, List<TimeInterval> free, TimeInterval window) {
        if (meeting.getRoom() == null) {
            return free;
        }
        List<TimeInterval> booked = meetings.findConfirmedInRoom(meeting.getRoom().getId(), window.start(), window.end())
                .stream()
                .map(other -> new TimeInterval(other.getStartTime(), other.getEndTime()))
                .toList();
        return Intervals.subtract(free, booked);
    }

    private int limit(Integer requested) {
        int wanted = requested == null ? properties.defaultLimit() : requested;
        return Math.min(wanted, properties.maxLimit());
    }

    private static SlotProposalResponse toResponse(SlotProposal proposal) {
        return new SlotProposalResponse(
                proposal.getId(),
                proposal.getStartTime(),
                proposal.getEndTime(),
                Math.round(proposal.getScore() * 1000.0) / 10.0,
                proposal.getExplanation(),
                proposal.isSelected());
    }

    private Meeting find(UUID id) {
        return meetings.findById(id).orElseThrow(() -> new ResourceNotFoundException("Meeting not found"));
    }
}
