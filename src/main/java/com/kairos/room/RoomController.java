package com.kairos.room;

import com.kairos.common.config.OpenApiConfig;
import com.kairos.common.web.PageResponse;
import com.kairos.room.dto.RoomRequest;
import com.kairos.room.dto.RoomResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/** Any signed-in user may browse rooms; administrators and moderators manage them. */
@RestController
@RequestMapping("/api/rooms")
@RequiredArgsConstructor
@Tag(name = "Rooms")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class RoomController {

    private final RoomService roomService;

    @GetMapping
    @Operation(summary = "List rooms (paged, filter by active flag and minimum capacity)")
    public PageResponse<RoomResponse> list(@RequestParam(required = false) Boolean active,
                                           @RequestParam(defaultValue = "0") int minCapacity,
                                           @ParameterObject Pageable pageable) {
        return roomService.list(active, minCapacity, pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a room")
    public RoomResponse get(@PathVariable UUID id) {
        return roomService.get(id);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a room")
    public RoomResponse create(@Valid @RequestBody RoomRequest request) {
        return roomService.create(request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    @Operation(summary = "Update a room")
    public RoomResponse update(@PathVariable UUID id, @Valid @RequestBody RoomRequest request) {
        return roomService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a room")
    public void delete(@PathVariable UUID id) {
        roomService.delete(id);
    }
}
