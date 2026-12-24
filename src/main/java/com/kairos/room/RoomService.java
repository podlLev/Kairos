package com.kairos.room;

import com.kairos.common.exception.ConflictException;
import com.kairos.common.exception.ResourceNotFoundException;
import com.kairos.common.web.PageResponse;
import com.kairos.common.web.SortValidator;
import com.kairos.room.dto.RoomRequest;
import com.kairos.room.dto.RoomResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class RoomService {

    private static final Set<String> SORTABLE = Set.of("name", "capacity", "createdAt");

    private final RoomRepository rooms;
    private final RoomMapper mapper;

    @Transactional(readOnly = true)
    public PageResponse<RoomResponse> list(Boolean active, int minCapacity, Pageable pageable) {
        Pageable safe = SortValidator.restrict(pageable, SORTABLE, Sort.by("name"));
        int capacity = Math.max(0, minCapacity);
        Page<Room> page = active == null
                ? rooms.findByCapacityGreaterThanEqual(capacity, safe)
                : rooms.findByActiveAndCapacityGreaterThanEqual(active, capacity, safe);
        return PageResponse.from(page.map(mapper::toResponse));
    }

    @Transactional(readOnly = true)
    public RoomResponse get(UUID id) {
        return mapper.toResponse(find(id));
    }

    @Transactional
    public RoomResponse create(RoomRequest request) {
        String name = request.name().trim();
        if (rooms.existsByNameIgnoreCase(name)) {
            throw new ConflictException("A room with this name already exists");
        }
        Room room = Room.builder()
                .name(name)
                .capacity(request.capacity())
                .location(request.location())
                .active(request.active() == null || request.active())
                .build();
        return mapper.toResponse(rooms.saveAndFlush(room));
    }

    @Transactional
    public RoomResponse update(UUID id, RoomRequest request) {
        Room room = find(id);
        String name = request.name().trim();
        if (rooms.existsByNameIgnoreCaseAndIdNot(name, id)) {
            throw new ConflictException("A room with this name already exists");
        }
        room.setName(name);
        room.setCapacity(request.capacity());
        room.setLocation(request.location());
        if (request.active() != null) {
            room.setActive(request.active());
        }
        return mapper.toResponse(room);
    }

    @Transactional
    public void delete(UUID id) {
        rooms.delete(find(id));
    }

    private Room find(UUID id) {
        return rooms.findById(id).orElseThrow(() -> new ResourceNotFoundException("Room not found"));
    }
}
