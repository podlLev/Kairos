package com.kairos.meeting;

import com.kairos.common.config.OpenApiConfig;
import com.kairos.common.web.PageResponse;
import com.kairos.meeting.dto.CreateMeetingRequest;
import com.kairos.meeting.dto.MeetingResponse;
import com.kairos.meeting.dto.MeetingSummary;
import com.kairos.meeting.dto.UpdateMeetingRequest;
import com.kairos.security.AuthenticatedUser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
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

@RestController
@RequestMapping("/api/meetings")
@RequiredArgsConstructor
@Tag(name = "Meetings")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class MeetingController {

    private final MeetingService meetingService;

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a draft meeting; the caller becomes the organizer")
    public MeetingResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateMeetingRequest request) {
        return meetingService.create(request, AuthenticatedUser.from(jwt));
    }

    @GetMapping
    @Operation(summary = "List meetings I organize or take part in (optionally by status)")
    public PageResponse<MeetingSummary> list(@AuthenticationPrincipal Jwt jwt,
                                             @RequestParam(required = false) MeetingStatus status,
                                             @ParameterObject Pageable pageable) {
        return meetingService.list(status, AuthenticatedUser.from(jwt), pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a meeting with its participants")
    public MeetingResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return meetingService.get(id, AuthenticatedUser.from(jwt));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a meeting (organizer or administrator)")
    public MeetingResponse update(@AuthenticationPrincipal Jwt jwt,
                                  @PathVariable UUID id,
                                  @Valid @RequestBody UpdateMeetingRequest request) {
        return meetingService.update(id, request, AuthenticatedUser.from(jwt));
    }
}
