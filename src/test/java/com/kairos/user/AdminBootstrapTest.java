package com.kairos.user;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminBootstrapTest {

    @Mock
    private UserRepository users;
    @Mock
    private PasswordEncoder passwordEncoder;

    @Test
    void createsAdministratorWhenNoneExists() {
        when(users.existsByRole(Role.ADMIN)).thenReturn(false);
        when(passwordEncoder.encode("Secret123")).thenReturn("{hash}");

        bootstrap(true).run(null);

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("admin@example.com");
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("{hash}");
        assertThat(saved.getValue().getRole()).isEqualTo(Role.ADMIN);
    }

    @Test
    void doesNothingWhenAnAdministratorAlreadyExists() {
        when(users.existsByRole(Role.ADMIN)).thenReturn(true);

        bootstrap(true).run(null);

        verify(users, never()).save(any());
    }

    @Test
    void doesNothingWhenDisabled() {
        bootstrap(false).run(null);

        verifyNoInteractions(users, passwordEncoder);
    }

    private AdminBootstrap bootstrap(boolean enabled) {
        return new AdminBootstrap(users, passwordEncoder,
                new BootstrapAdminProperties(enabled, " Admin@Example.com ", "Secret123", "Root"));
    }
}
