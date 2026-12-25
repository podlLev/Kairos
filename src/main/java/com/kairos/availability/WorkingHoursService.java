package com.kairos.availability;

import com.kairos.availability.dto.SaveWorkingHoursRequest;
import com.kairos.availability.dto.WorkingHoursEntry;
import com.kairos.availability.dto.WorkingHoursResponse;
import com.kairos.common.exception.BadRequestException;
import com.kairos.user.User;
import com.kairos.user.UserNotFoundException;
import com.kairos.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class WorkingHoursService {

    private final WorkingHoursRepository workingHours;
    private final UserRepository users;

    @Transactional(readOnly = true)
    public WorkingHoursResponse get(UUID userId) {
        User user = users.findById(userId).orElseThrow(UserNotFoundException::new);
        // Sorted in Java: the column holds the day name, so ORDER BY would sort alphabetically.
        List<WorkingHoursEntry> stored = workingHours.findByUserId(userId).stream()
                .map(row -> new WorkingHoursEntry(row.getDayOfWeek(), row.getStartTime(), row.getEndTime()))
                .sorted(Comparator.comparing(WorkingHoursEntry::dayOfWeek))
                .toList();
        return stored.isEmpty()
                ? new WorkingHoursResponse(user.getTimeZone(), true, DefaultWorkingHours.ENTRIES)
                : new WorkingHoursResponse(user.getTimeZone(), false, stored);
    }

    @Transactional
    public WorkingHoursResponse replace(UUID userId, SaveWorkingHoursRequest request) {
        validate(request.days());
        User user = users.findById(userId).orElseThrow(UserNotFoundException::new);

        workingHours.deleteByUserId(userId);
        User owner = users.getReferenceById(userId);
        List<WorkingHoursEntry> sorted = request.days().stream()
                .sorted(Comparator.comparing(WorkingHoursEntry::dayOfWeek))
                .toList();
        workingHours.saveAll(sorted.stream()
                .map(entry -> WorkingHours.builder()
                        .user(owner)
                        .dayOfWeek(entry.dayOfWeek())
                        .startTime(entry.startTime())
                        .endTime(entry.endTime())
                        .build())
                .toList());
        return new WorkingHoursResponse(user.getTimeZone(), false, sorted);
    }

    private static void validate(List<WorkingHoursEntry> days) {
        Set<DayOfWeek> seen = EnumSet.noneOf(DayOfWeek.class);
        for (WorkingHoursEntry entry : days) {
            if (!entry.endTime().isAfter(entry.startTime())) {
                throw new BadRequestException("endTime must be after startTime for " + entry.dayOfWeek());
            }
            if (!seen.add(entry.dayOfWeek())) {
                throw new BadRequestException("Working hours for " + entry.dayOfWeek() + " are given more than once");
            }
        }
    }
}
