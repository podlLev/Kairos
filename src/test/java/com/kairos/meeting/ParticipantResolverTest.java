package com.kairos.meeting;

import com.kairos.common.exception.ResourceNotFoundException;
import com.kairos.user.User;
import com.kairos.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ParticipantResolverTest {

    @Mock
    private UserRepository users;

    @InjectMocks
    private ParticipantResolver resolver;

    @Test
    void excludesTheOrganizerAndLoadsTheOthersById() {
        User organizer = user("org@example.com");
        User anna = user("anna@example.com");
        when(users.findAllById(Set.of(anna.getId()))).thenReturn(List.of(anna));

        ParticipantResolver.Attendees attendees = resolver.resolve(
                Set.of(organizer.getId(), anna.getId()), null, organizer.getId());

        assertThat(attendees.internal()).containsExactly(anna);
        assertThat(attendees.external()).isEmpty();
    }

    @Test
    void failsWhenAUserIdIsUnknown() {
        UUID unknown = UUID.randomUUID();
        when(users.findAllById(Set.of(unknown))).thenReturn(List.of());

        assertThatThrownBy(() -> resolver.resolve(Set.of(unknown), null, UUID.randomUUID()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void treatsAnEmailOfARegisteredUserAsThatUser() {
        User anna = user("anna@example.com");
        when(users.findByLowerEmailIn(any())).thenReturn(List.of(anna));

        ParticipantResolver.Attendees attendees = resolver.resolve(
                null, Set.of(" Anna@Example.com ", "client@example.org"), UUID.randomUUID());

        assertThat(attendees.internal()).containsExactly(anna);
        assertThat(attendees.external()).containsExactly("client@example.org");
    }

    @Test
    void doesNotInviteTheSamePersonTwice() {
        User anna = user("anna@example.com");
        when(users.findAllById(Set.of(anna.getId()))).thenReturn(List.of(anna));
        when(users.findByLowerEmailIn(any())).thenReturn(List.of(anna));

        ParticipantResolver.Attendees attendees = resolver.resolve(
                Set.of(anna.getId()), Set.of("anna@example.com", "ANNA@example.com"), UUID.randomUUID());

        assertThat(attendees.internal()).containsExactly(anna);
        assertThat(attendees.external()).isEmpty();
    }

    @Test
    void ignoresTheOrganizersOwnEmail() {
        User organizer = user("org@example.com");
        when(users.findByLowerEmailIn(any())).thenReturn(List.of(organizer));

        ParticipantResolver.Attendees attendees = resolver.resolve(
                null, Set.of("org@example.com"), organizer.getId());

        assertThat(attendees.size()).isZero();
    }

    @Test
    void doesNothingForEmptyInput() {
        ParticipantResolver.Attendees attendees = resolver.resolve(Set.of(), Set.of(), UUID.randomUUID());

        assertThat(attendees.size()).isZero();
        verifyNoInteractions(users);
    }

    private static User user(String email) {
        User user = User.builder().email(email).passwordHash("x").fullName("Test").build();
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
        return user;
    }
}
