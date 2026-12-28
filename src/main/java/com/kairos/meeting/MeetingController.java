package com.kairos.meeting;

import com.kairos.common.config.OpenApiConfig;
import com.kairos.common.web.PageResponse;
import com.kairos.meeting.dto.AddParticipantsRequest;
import com.kairos.meeting.dto.ConfirmMeetingRequest;
import com.kairos.meeting.dto.CreateMeetingRequest;
import com.kairos.meeting.dto.MeetingResponse;
import com.kairos.meeting.dto.MeetingSummary;
import com.kairos.meeting.dto.RespondRequest;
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

@RestController
@RequestMapping("/api/meetings")
@RequiredArgsConstructor
@Tag(name = "Meetings")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class MeetingController {

    private final MeetingService meetingService;
    private final MeetingParticipantService participantService;
    private final MeetingLifecycleService lifecycleService;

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

    @PostMapping("/{id}/participants")
    @Operation(summary = "Add registered users and external e-mails to a draft meeting")
    public MeetingResponse addParticipants(@AuthenticationPrincipal Jwt jwt,
                                           @PathVariable UUID id,
                                           @Valid @RequestBody AddParticipantsRequest request) {
        return participantService.add(id, request, AuthenticatedUser.from(jwt));
    }

    @DeleteMapping("/{id}/participants/{participantId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove a participant from a draft meeting")
    public void removeParticipant(@AuthenticationPrincipal Jwt jwt,
                                  @PathVariable UUID id,
                                  @PathVariable UUID participantId) {
        participantService.remove(id, participantId, AuthenticatedUser.from(jwt));
    }

    @PostMapping("/{id}/respond")
    @Operation(summary = "Accept or decline the invitation to a confirmed meeting")
    public MeetingResponse respond(@AuthenticationPrincipal Jwt jwt,
                                   @PathVariable UUID id,
                                   @Valid @RequestBody RespondRequest request) {
        return participantService.respond(id, request.status(), AuthenticatedUser.from(jwt));
    }

    @PostMapping("/{id}/confirm")
    @Operation(summary = "Confirm the meeting at the chosen start: checks that all participants and the room are free")
    public MeetingResponse confirm(@AuthenticationPrincipal Jwt jwt,
                                   @PathVariable UUID id,
                                   @Valid @RequestBody ConfirmMeetingRequest request) {
        return lifecycleService.confirm(id, request, AuthenticatedUser.from(jwt));
    }

    @PostMapping("/{id}/cancel")
    @Operation(summary = "Cancel the meeting and free the calendars of its participants")
    public MeetingResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable UUID id) {
        return lifecycleService.cancel(id, AuthenticatedUser.from(jwt));
    }
}
