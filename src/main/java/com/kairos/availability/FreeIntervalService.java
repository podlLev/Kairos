package com.kairos.availability;

import com.kairos.availability.dto.FreeInterval;
import com.kairos.availability.dto.FreeSlotsRequest;
import com.kairos.availability.dto.FreeSlotsResponse;
import com.kairos.availability.dto.WorkingHoursEntry;
import com.kairos.common.exception.BadRequestException;
import com.kairos.common.exception.ResourceNotFoundException;
import com.kairos.user.User;
import com.kairos.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Computes when users are free: each user's working windows (in their own time zone) minus their
 * busy slots, intersected across all users. The data of all users is loaded with one query per
 * table, never one query per user.
 */
@Service
@RequiredArgsConstructor
public class FreeIntervalService {

    static final Duration MAX_RANGE = Duration.ofDays(31);

    private final UserRepository users;
    private final WorkingHoursRepository workingHours;
    private final BusySlotRepository busySlots;
    private final WorkingWindowCalculator calculator;

    @Transactional(readOnly = true)
    public FreeSlotsResponse find(FreeSlotsRequest request) {
        if (!request.to().isAfter(request.from())) {
            throw new BadRequestException("The end must be after the start");
        }
        if (Duration.between(request.from(), request.to()).compareTo(MAX_RANGE) > 0) {
            throw new BadRequestException("The range must not exceed " + MAX_RANGE.toDays() + " days");
        }
        List<TimeInterval> intervals = commonFreeIntervals(
                request.userIds(),
                new TimeInterval(request.from(), request.to()),
                Duration.ofMinutes(request.durationMinutes()));
        return new FreeSlotsResponse(intervals.stream().map(FreeInterval::of).toList());
    }

    /** Windows inside {@code range} in which every user is free for at least {@code minimum}. */
    @Transactional(readOnly = true)
    public List<TimeInterval> commonFreeIntervals(Set<UUID> userIds, TimeInterval range, Duration minimum) {
        List<User> found = users.findAllById(userIds);
        if (found.size() != userIds.size()) {
            throw new ResourceNotFoundException("One or more users were not found");
        }

        Map<UUID, List<WorkingHoursEntry>> schedules = workingHours.findByUserIdIn(userIds).stream()
                .collect(Collectors.groupingBy(
                        row -> row.getUser().getId(),
                        Collectors.mapping(row -> new WorkingHoursEntry(
                                row.getDayOfWeek(), row.getStartTime(), row.getEndTime()), Collectors.toList())));
        Map<UUID, List<TimeInterval>> busy = busySlots.findOverlapping(userIds, range.start(), range.end()).stream()
                .collect(Collectors.groupingBy(
                        slot -> slot.getUser().getId(),
                        Collectors.mapping(slot -> new TimeInterval(slot.getStartTime(), slot.getEndTime()),
                                Collectors.toList())));

        List<List<TimeInterval>> freePerUser = found.stream()
                .map(user -> freeIntervals(user,
                        schedules.getOrDefault(user.getId(), DefaultWorkingHours.ENTRIES),
                        busy.getOrDefault(user.getId(), List.of()),
                        range))
                .toList();
        return Intervals.atLeast(Intervals.intersectAll(freePerUser), minimum);
    }

    private List<TimeInterval> freeIntervals(User user,
                                             Collection<WorkingHoursEntry> schedule,
                                             Collection<TimeInterval> busy,
                                             TimeInterval range) {
        List<TimeInterval> windows = calculator.windows(schedule, ZoneId.of(user.getTimeZone()), range);
        return Intervals.subtract(windows, busy);
    }
}
