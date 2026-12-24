package com.kairos.team;

import com.kairos.common.config.OpenApiConfig;
import com.kairos.common.web.PageResponse;
import com.kairos.security.AuthenticatedUser;
import com.kairos.team.dto.AssignModeratorRequest;
import com.kairos.team.dto.CreateTeamRequest;
import com.kairos.team.dto.TeamResponse;
import com.kairos.team.dto.UpdateTeamRequest;
import com.kairos.user.dto.UserResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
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
@RequestMapping("/api/teams")
@RequiredArgsConstructor
@Tag(name = "Teams")
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH)
public class TeamController {

    private final TeamService teamService;

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    @Operation(summary = "List teams (paged, optional search by name)")
    public PageResponse<TeamResponse> list(@RequestParam(required = false) String q,
                                           @ParameterObject Pageable pageable) {
        return teamService.list(q, pageable);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    @Operation(summary = "Get a team")
    public TeamResponse get(@PathVariable UUID id) {
        return teamService.get(id);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a team (a moderator becomes its moderator)")
    public TeamResponse create(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody CreateTeamRequest request) {
        return teamService.create(request, AuthenticatedUser.from(jwt));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    @Operation(summary = "Update a team (administrator or its moderator)")
    public TeamResponse update(@PathVariable UUID id,
                               @AuthenticationPrincipal Jwt jwt,
                               @Valid @RequestBody UpdateTeamRequest request) {
        return teamService.update(id, request, AuthenticatedUser.from(jwt));
    }

    @PutMapping("/{id}/moderator")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Assign or clear the moderator of a team")
    public TeamResponse assignModerator(@PathVariable UUID id, @Valid @RequestBody AssignModeratorRequest request) {
        return teamService.assignModerator(id, request.moderatorId());
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a team")
    public void delete(@PathVariable UUID id) {
        teamService.delete(id);
    }

    @GetMapping("/{id}/members")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    @Operation(summary = "List team members")
    public PageResponse<UserResponse> members(@PathVariable UUID id, @ParameterObject Pageable pageable) {
        return teamService.members(id, pageable);
    }

    @PutMapping("/{id}/members/{userId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    @Operation(summary = "Add a user to the team")
    public UserResponse addMember(@PathVariable UUID id,
                                  @PathVariable UUID userId,
                                  @AuthenticationPrincipal Jwt jwt) {
        return teamService.addMember(id, userId, AuthenticatedUser.from(jwt));
    }

    @DeleteMapping("/{id}/members/{userId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MODERATOR')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Remove a user from the team")
    public void removeMember(@PathVariable UUID id,
                             @PathVariable UUID userId,
                             @AuthenticationPrincipal Jwt jwt) {
        teamService.removeMember(id, userId, AuthenticatedUser.from(jwt));
    }
}
