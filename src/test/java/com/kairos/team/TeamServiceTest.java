package com.kairos.team;

import com.kairos.common.exception.BadRequestException;
import com.kairos.common.exception.ConflictException;
import com.kairos.common.exception.ResourceNotFoundException;
import com.kairos.security.AuthenticatedUser;
import com.kairos.team.dto.CreateTeamRequest;
import com.kairos.team.dto.UpdateTeamRequest;
import com.kairos.user.Role;
import com.kairos.user.User;
import com.kairos.user.UserMapper;
import com.kairos.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TeamServiceTest {

    @Mock
    private TeamRepository teams;
    @Mock
    private UserRepository users;
    @Mock
    private TeamMapper teamMapper;
    @Mock
    private UserMapper userMapper;

    @InjectMocks
    private TeamService service;

    @Test
    void moderatorOfAnotherTeamCannotUpdate() {
        User owner = user(Role.MODERATOR);
        User stranger = user(Role.MODERATOR);
        Team team = team("Old", owner);
        when(teams.findById(team.getId())).thenReturn(Optional.of(team));

        assertThatThrownBy(() -> service.update(team.getId(), new UpdateTeamRequest("New", null), actor(stranger)))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(team.getName()).isEqualTo("Old");
    }

    @Test
    void moderatorOfTheTeamCanUpdateIt() {
        User owner = user(Role.MODERATOR);
        Team team = team("Old", owner);
        when(teams.findById(team.getId())).thenReturn(Optional.of(team));
        when(teams.existsByNameIgnoreCase("New")).thenReturn(false);

        service.update(team.getId(), new UpdateTeamRequest(" New ", "text"), actor(owner));

        assertThat(team.getName()).isEqualTo("New");
        assertThat(team.getDescription()).isEqualTo("text");
    }

    @Test
    void updateRejectsNameOfAnotherTeam() {
        User admin = user(Role.ADMIN);
        Team team = team("Old", null);
        when(teams.findById(team.getId())).thenReturn(Optional.of(team));
        when(teams.existsByNameIgnoreCase("Taken")).thenReturn(true);

        assertThatThrownBy(() -> service.update(team.getId(), new UpdateTeamRequest("Taken", null), actor(admin)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void administratorCanUpdateAnyTeam() {
        User admin = user(Role.ADMIN);
        Team team = team("Old", null);
        when(teams.findById(team.getId())).thenReturn(Optional.of(team));
        when(teams.existsByNameIgnoreCase("New")).thenReturn(false);

        service.update(team.getId(), new UpdateTeamRequest("New", null), actor(admin));

        assertThat(team.getName()).isEqualTo("New");
    }

    @Test
    void moderatorWhoCreatesATeamBecomesItsModerator() {
        User moderator = user(Role.MODERATOR);
        when(teams.existsByNameIgnoreCase("Dev")).thenReturn(false);
        when(users.findById(moderator.getId())).thenReturn(Optional.of(moderator));
        when(teams.saveAndFlush(any(Team.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.create(new CreateTeamRequest("Dev", null, null), actor(moderator));

        ArgumentCaptor<Team> saved = ArgumentCaptor.forClass(Team.class);
        verify(teams).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getModerator()).isSameAs(moderator);
    }

    @Test
    void moderatorCannotCreateATeamForSomeoneElse() {
        User moderator = user(Role.MODERATOR);
        when(teams.existsByNameIgnoreCase("Dev")).thenReturn(false);

        assertThatThrownBy(() -> service.create(
                new CreateTeamRequest("Dev", null, UUID.randomUUID()), actor(moderator)))
                .isInstanceOf(AccessDeniedException.class);
        verify(teams, never()).saveAndFlush(any());
    }

    @Test
    void administratorCannotSetAPlainUserAsModerator() {
        User admin = user(Role.ADMIN);
        User plain = user(Role.USER);
        when(teams.existsByNameIgnoreCase("Dev")).thenReturn(false);
        when(users.findById(plain.getId())).thenReturn(Optional.of(plain));

        assertThatThrownBy(() -> service.create(new CreateTeamRequest("Dev", null, plain.getId()), actor(admin)))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void assignModeratorRejectsPlainUser() {
        Team team = team("Dev", null);
        User plain = user(Role.USER);
        when(teams.findById(team.getId())).thenReturn(Optional.of(team));
        when(users.findById(plain.getId())).thenReturn(Optional.of(plain));

        assertThatThrownBy(() -> service.assignModerator(team.getId(), plain.getId()))
                .isInstanceOf(BadRequestException.class);
        assertThat(team.getModerator()).isNull();
    }

    @Test
    void assignModeratorWithNullClearsTheModerator() {
        Team team = team("Dev", user(Role.MODERATOR));
        when(teams.findById(team.getId())).thenReturn(Optional.of(team));

        service.assignModerator(team.getId(), null);

        assertThat(team.getModerator()).isNull();
    }

    @Test
    void moderatorCannotTakeAMemberFromAnotherTeam() {
        User moderator = user(Role.MODERATOR);
        Team own = team("Own", moderator);
        Team other = team("Other", null);
        User member = user(Role.USER);
        member.setTeam(other);
        when(teams.findById(own.getId())).thenReturn(Optional.of(own));
        when(users.findById(member.getId())).thenReturn(Optional.of(member));

        assertThatThrownBy(() -> service.addMember(own.getId(), member.getId(), actor(moderator)))
                .isInstanceOf(AccessDeniedException.class);
        assertThat(member.getTeam()).isSameAs(other);
    }

    @Test
    void administratorCanMoveAMemberBetweenTeams() {
        User admin = user(Role.ADMIN);
        Team target = team("Target", null);
        Team other = team("Other", null);
        User member = user(Role.USER);
        member.setTeam(other);
        when(teams.findById(target.getId())).thenReturn(Optional.of(target));
        when(users.findById(member.getId())).thenReturn(Optional.of(member));

        service.addMember(target.getId(), member.getId(), actor(admin));

        assertThat(member.getTeam()).isSameAs(target);
    }

    @Test
    void moderatorCanAddAUserWithoutATeam() {
        User moderator = user(Role.MODERATOR);
        Team own = team("Own", moderator);
        User member = user(Role.USER);
        when(teams.findById(own.getId())).thenReturn(Optional.of(own));
        when(users.findById(member.getId())).thenReturn(Optional.of(member));

        service.addMember(own.getId(), member.getId(), actor(moderator));

        assertThat(member.getTeam()).isSameAs(own);
    }

    @Test
    void removeMemberRejectsUserOutsideTheTeam() {
        User moderator = user(Role.MODERATOR);
        Team own = team("Own", moderator);
        User outsider = user(Role.USER);
        when(teams.findById(own.getId())).thenReturn(Optional.of(own));
        when(users.findById(outsider.getId())).thenReturn(Optional.of(outsider));

        assertThatThrownBy(() -> service.removeMember(own.getId(), outsider.getId(), actor(moderator)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void removeMemberClearsTheTeam() {
        User moderator = user(Role.MODERATOR);
        Team own = team("Own", moderator);
        User member = user(Role.USER);
        member.setTeam(own);
        when(teams.findById(own.getId())).thenReturn(Optional.of(own));
        when(users.findById(member.getId())).thenReturn(Optional.of(member));

        service.removeMember(own.getId(), member.getId(), actor(moderator));

        assertThat(member.getTeam()).isNull();
    }

    private static AuthenticatedUser actor(User user) {
        return new AuthenticatedUser(user.getId(), user.getRole());
    }

    private static User user(Role role) {
        User user = User.builder().email(UUID.randomUUID() + "@example.com").passwordHash("x")
                .fullName("Test").role(role).build();
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        return user;
    }

    private static Team team(String name, User moderator) {
        Team team = Team.builder().name(name).moderator(moderator).build();
        ReflectionTestUtils.setField(team, "id", UUID.randomUUID());
        return team;
    }
}
