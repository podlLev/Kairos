package com.kairos.team;

import com.kairos.common.exception.BadRequestException;
import com.kairos.common.exception.ConflictException;
import com.kairos.common.exception.ResourceNotFoundException;
import com.kairos.common.web.PageResponse;
import com.kairos.common.web.SortValidator;
import com.kairos.security.AuthenticatedUser;
import com.kairos.team.dto.CreateTeamRequest;
import com.kairos.team.dto.TeamResponse;
import com.kairos.team.dto.UpdateTeamRequest;
import com.kairos.user.Role;
import com.kairos.user.User;
import com.kairos.user.UserMapper;
import com.kairos.user.UserNotFoundException;
import com.kairos.user.UserRepository;
import com.kairos.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;
import java.util.UUID;

/**
 * Team management. Administrators manage every team; a moderator manages only the teams
 * where they are the moderator. Method security on the controller guarantees the caller is at
 * least a moderator, this service enforces the ownership rules.
 */
@Service
@RequiredArgsConstructor
public class TeamService {

    private static final Set<String> TEAM_SORTABLE = Set.of("name", "createdAt");
    private static final Set<String> MEMBER_SORTABLE = Set.of("fullName", "email", "createdAt");

    private final TeamRepository teams;
    private final UserRepository users;
    private final TeamMapper teamMapper;
    private final UserMapper userMapper;

    @Transactional(readOnly = true)
    public PageResponse<TeamResponse> list(String text, Pageable pageable) {
        Pageable safe = SortValidator.restrict(pageable, TEAM_SORTABLE, Sort.by("name"));
        Page<Team> page = (text == null || text.isBlank())
                ? teams.findAll(safe)
                : teams.findByNameContainingIgnoreCase(text.trim(), safe);
        return PageResponse.from(page.map(teamMapper::toResponse));
    }

    @Transactional(readOnly = true)
    public TeamResponse get(UUID id) {
        return teamMapper.toResponse(findTeam(id));
    }

    @Transactional
    public TeamResponse create(CreateTeamRequest request, AuthenticatedUser actor) {
        String name = request.name().trim();
        if (teams.existsByNameIgnoreCase(name)) {
            throw new ConflictException("A team with this name already exists");
        }
        Team team = Team.builder()
                .name(name)
                .description(request.description())
                .moderator(resolveModeratorOnCreate(request.moderatorId(), actor))
                .build();
        return teamMapper.toResponse(teams.saveAndFlush(team));
    }

    @Transactional
    public TeamResponse update(UUID id, UpdateTeamRequest request, AuthenticatedUser actor) {
        Team team = findTeam(id);
        assertCanManage(team, actor);

        String name = request.name().trim();
        if (!name.equalsIgnoreCase(team.getName()) && teams.existsByNameIgnoreCase(name)) {
            throw new ConflictException("A team with this name already exists");
        }
        team.setName(name);
        team.setDescription(request.description());
        return teamMapper.toResponse(team);
    }

    /** Administrators only (enforced on the controller). A null id clears the moderator. */
    @Transactional
    public TeamResponse assignModerator(UUID id, UUID moderatorId) {
        Team team = findTeam(id);
        team.setModerator(moderatorId == null ? null : requireModeratorCandidate(moderatorId));
        return teamMapper.toResponse(team);
    }

    @Transactional
    public void delete(UUID id) {
        teams.delete(findTeam(id));
    }

    @Transactional(readOnly = true)
    public PageResponse<UserResponse> members(UUID teamId, Pageable pageable) {
        findTeam(teamId);
        Pageable safe = SortValidator.restrict(pageable, MEMBER_SORTABLE, Sort.by("fullName"));
        return PageResponse.from(users.findByTeamId(teamId, safe).map(userMapper::toResponse));
    }

    @Transactional
    public UserResponse addMember(UUID teamId, UUID userId, AuthenticatedUser actor) {
        Team team = findTeam(teamId);
        assertCanManage(team, actor);

        User user = users.findById(userId).orElseThrow(UserNotFoundException::new);
        boolean inAnotherTeam = user.getTeam() != null && !user.getTeam().getId().equals(teamId);
        if (inAnotherTeam && !actor.isAdmin()) {
            throw new AccessDeniedException("The user already belongs to another team; ask an administrator to move them");
        }
        user.setTeam(team);
        return userMapper.toResponse(user);
    }

    @Transactional
    public void removeMember(UUID teamId, UUID userId, AuthenticatedUser actor) {
        Team team = findTeam(teamId);
        assertCanManage(team, actor);

        User user = users.findById(userId).orElseThrow(UserNotFoundException::new);
        if (user.getTeam() == null || !user.getTeam().getId().equals(teamId)) {
            throw new ResourceNotFoundException("The user is not a member of this team");
        }
        user.setTeam(null);
    }

    private User resolveModeratorOnCreate(UUID requestedModeratorId, AuthenticatedUser actor) {
        if (actor.isAdmin()) {
            return requestedModeratorId == null ? null : requireModeratorCandidate(requestedModeratorId);
        }
        if (requestedModeratorId != null && !requestedModeratorId.equals(actor.id())) {
            throw new AccessDeniedException("A moderator can only create teams that they moderate themselves");
        }
        return users.findById(actor.id()).orElseThrow(UserNotFoundException::new);
    }

    private User requireModeratorCandidate(UUID userId) {
        User user = users.findById(userId).orElseThrow(UserNotFoundException::new);
        if (user.getRole() != Role.MODERATOR && user.getRole() != Role.ADMIN) {
            throw new BadRequestException("The moderator must have the MODERATOR or ADMIN role");
        }
        return user;
    }

    private void assertCanManage(Team team, AuthenticatedUser actor) {
        boolean isModeratorOfTeam = team.getModerator() != null && team.getModerator().getId().equals(actor.id());
        if (!actor.isAdmin() && !isModeratorOfTeam) {
            throw new AccessDeniedException("Only an administrator or the moderator of the team can do this");
        }
    }

    private Team findTeam(UUID id) {
        return teams.findById(id).orElseThrow(() -> new ResourceNotFoundException("Team not found"));
    }
}
