package com.kairos.user;

import com.kairos.auth.exception.EmailAlreadyExistsException;
import com.kairos.common.exception.BadRequestException;
import com.kairos.common.exception.ConflictException;
import com.kairos.security.AuthenticatedUser;
import com.kairos.user.dto.AdminUpdateUserRequest;
import com.kairos.user.dto.CreateUserRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository users;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private UserMapper mapper;

    @InjectMocks
    private UserService service;

    @Test
    void createRejectsAlreadyUsedEmail() {
        when(users.existsByEmailIgnoreCase("new@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.create(createRequest(" New@Example.com ", Role.USER)))
                .isInstanceOf(EmailAlreadyExistsException.class);
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void createStoresNormalizedUserWithRequestedRoleAndDefaults() {
        when(users.existsByEmailIgnoreCase("new@example.com")).thenReturn(false);
        when(passwordEncoder.encode("Passw0rd!x")).thenReturn("{hash}");
        when(users.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.create(createRequest(" New@Example.com ", Role.MODERATOR));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("new@example.com");
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("{hash}");
        assertThat(saved.getValue().getRole()).isEqualTo(Role.MODERATOR);
        assertThat(saved.getValue().getTimeZone()).isEqualTo("UTC");
        assertThat(saved.getValue().getLocale()).isEqualTo("uk");
    }

    @Test
    void adminCannotDemoteThemselves() {
        User admin = user(Role.ADMIN);
        when(users.findById(admin.getId())).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> service.adminUpdate(admin.getId(), update(Role.USER, true), actor(admin)))
                .isInstanceOf(BadRequestException.class);
        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
    }

    @Test
    void adminCannotDisableThemselves() {
        User admin = user(Role.ADMIN);
        when(users.findById(admin.getId())).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> service.adminUpdate(admin.getId(), update(Role.ADMIN, false), actor(admin)))
                .isInstanceOf(BadRequestException.class);
        assertThat(admin.isEnabled()).isTrue();
    }

    @Test
    void adminCanEditOwnProfileWithoutChangingRole() {
        User admin = user(Role.ADMIN);
        when(users.findById(admin.getId())).thenReturn(Optional.of(admin));

        service.adminUpdate(admin.getId(), update(Role.ADMIN, true), actor(admin));

        assertThat(admin.getFullName()).isEqualTo("Renamed");
    }

    @Test
    void adminChangesRoleAndEnabledFlagOfAnotherUser() {
        User admin = user(Role.ADMIN);
        User other = user(Role.USER);
        when(users.findById(other.getId())).thenReturn(Optional.of(other));

        service.adminUpdate(other.getId(), update(Role.MODERATOR, false), actor(admin));

        assertThat(other.getRole()).isEqualTo(Role.MODERATOR);
        assertThat(other.isEnabled()).isFalse();
    }

    @Test
    void deleteRejectsOwnAccount() {
        User admin = user(Role.ADMIN);

        assertThatThrownBy(() -> service.delete(admin.getId(), actor(admin)))
                .isInstanceOf(BadRequestException.class);
        verifyNoInteractions(users);
    }

    @Test
    void deleteMapsForeignKeyViolationToConflict() {
        User admin = user(Role.ADMIN);
        User other = user(Role.USER);
        when(users.findById(other.getId())).thenReturn(Optional.of(other));
        doThrow(new DataIntegrityViolationException("fk")).when(users).flush();

        assertThatThrownBy(() -> service.delete(other.getId(), actor(admin)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void listSearchesWhenTextIsGiven() {
        when(users.search(eq("ann"), any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        service.list(" ann ", PageRequest.of(0, 20));

        verify(users).search(eq("ann"), any(Pageable.class));
        verify(users, never()).findAll(any(Pageable.class));
    }

    @Test
    void listReturnsEverythingWhenTextIsBlank() {
        when(users.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of()));

        service.list("  ", PageRequest.of(0, 20));

        verify(users).findAll(any(Pageable.class));
        verify(users, never()).search(any(), any());
    }

    private static CreateUserRequest createRequest(String email, Role role) {
        return new CreateUserRequest(email, "Passw0rd!x", " New User ", role, null, null);
    }

    private static AdminUpdateUserRequest update(Role role, boolean enabled) {
        return new AdminUpdateUserRequest("Renamed", "UTC", "en", role, enabled);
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
}
