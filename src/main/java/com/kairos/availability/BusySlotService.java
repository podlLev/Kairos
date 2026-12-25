package com.kairos.availability;

import com.kairos.availability.dto.BusySlotRequest;
import com.kairos.availability.dto.BusySlotResponse;
import com.kairos.common.exception.BadRequestException;
import com.kairos.common.exception.ResourceNotFoundException;
import com.kairos.user.User;
import com.kairos.user.UserNotFoundException;
import com.kairos.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** Manages the periods when a user is unavailable. Users can only touch their own slots. */
@Service
@RequiredArgsConstructor
public class BusySlotService {

    static final Duration MAX_RANGE = Duration.ofDays(366);

    private final BusySlotRepository busySlots;
    private final UserRepository users;
    private final BusySlotMapper mapper;

    @Transactional(readOnly = true)
    public List<BusySlotResponse> list(UUID userId, Instant from, Instant to) {
        requireValidRange(from, to);
        return busySlots.findForUser(userId, from, to).stream().map(mapper::toResponse).toList();
    }

    @Transactional
    public BusySlotResponse create(UUID userId, BusySlotRequest request) {
        requireValidRange(request.start(), request.end());
        BusySlotType type = request.type() != null ? request.type() : BusySlotType.PERSONAL;
        if (type == BusySlotType.MEETING) {
            throw new BadRequestException("Slots of type MEETING are created by the system, not by users");
        }
        User user = users.findById(userId).orElseThrow(UserNotFoundException::new);
        BusySlot slot = BusySlot.builder()
                .user(user)
                .startTime(request.start())
                .endTime(request.end())
                .type(type)
                .title(request.title())
                .build();
        return mapper.toResponse(busySlots.saveAndFlush(slot));
    }

    @Transactional
    public void delete(UUID userId, UUID slotId) {
        BusySlot slot = busySlots.findById(slotId)
                .filter(found -> found.getUser().getId().equals(userId))
                .orElseThrow(() -> new ResourceNotFoundException("Busy slot not found"));
        if (slot.getMeeting() != null) {
            throw new BadRequestException("A slot created by a meeting cannot be deleted; cancel the meeting instead");
        }
        busySlots.delete(slot);
    }

    static void requireValidRange(Instant from, Instant to) {
        if (!to.isAfter(from)) {
            throw new BadRequestException("The end must be after the start");
        }
        if (Duration.between(from, to).compareTo(MAX_RANGE) > 0) {
            throw new BadRequestException("The range must not exceed " + MAX_RANGE.toDays() + " days");
        }
    }
}
