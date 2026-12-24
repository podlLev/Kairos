package com.kairos.auth;

import com.kairos.auth.dto.ChangePasswordRequest;
import com.kairos.auth.dto.LoginRequest;
import com.kairos.auth.dto.RegisterRequest;
import com.kairos.auth.dto.TokenResponse;
import com.kairos.auth.exception.EmailAlreadyExistsException;
import com.kairos.auth.exception.InvalidCredentialsException;
import com.kairos.common.exception.BadRequestException;
import com.kairos.security.AccessToken;
import com.kairos.security.JwtService;
import com.kairos.user.Role;
import com.kairos.user.User;
import com.kairos.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository users;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private JwtService jwtService;
    @Mock
    private RefreshTokenService refreshTokenService;

    @InjectMocks
    private AuthService service;

    @Test
    void registerRejectsAlreadyUsedEmail() {
        when(users.existsByEmailIgnoreCase("anna@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.register(request(" Anna@Example.com ")))
                .isInstanceOf(EmailAlreadyExistsException.class);
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void registerStoresNormalizedEmailHashedPasswordAndUserRole() {
        when(users.existsByEmailIgnoreCase("anna@example.com")).thenReturn(false);
        when(passwordEncoder.encode("Passw0rd!x")).thenReturn("{bcrypt}hash");
        when(users.saveAndFlush(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.register(request(" Anna@Example.com "));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("anna@example.com");
        assertThat(saved.getValue().getPasswordHash()).isEqualTo("{bcrypt}hash");
        assertThat(saved.getValue().getRole()).isEqualTo(Role.USER);
        assertThat(saved.getValue().getTimeZone()).isEqualTo("UTC");
        assertThat(saved.getValue().getLocale()).isEqualTo("uk");
    }

    @Test
    void loginMapsAuthenticationFailureToInvalidCredentials() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("bad"));

        assertThatThrownBy(() -> service.login(new LoginRequest("anna@example.com", "wrong")))
                .isInstanceOf(InvalidCredentialsException.class);
        verify(refreshTokenService, never()).issue(any());
    }

    @Test
    void refreshReturnsNewTokenPair() {
        User user = User.builder().email("anna@example.com").passwordHash("x").fullName("Anna").build();
        when(refreshTokenService.rotate("old")).thenReturn(new RefreshTokenService.Rotation(user, "new-refresh"));
        when(jwtService.issueAccessToken(user)).thenReturn(new AccessToken("jwt", 900));

        TokenResponse response = service.refresh("old");

        assertThat(response.accessToken()).isEqualTo("jwt");
        assertThat(response.refreshToken()).isEqualTo("new-refresh");
        assertThat(response.tokenType()).isEqualTo("Bearer");
        assertThat(response.expiresIn()).isEqualTo(900);
    }

    @Test
    void changePasswordRejectsWrongCurrentPassword() {
        UUID id = UUID.randomUUID();
        User user = User.builder().email("anna@example.com").passwordHash("{old}").fullName("Anna").build();
        when(users.findById(id)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "{old}")).thenReturn(false);

        assertThatThrownBy(() -> service.changePassword(id, new ChangePasswordRequest("wrong", "NewPassw0rd")))
                .isInstanceOf(BadRequestException.class);
        assertThat(user.getPasswordHash()).isEqualTo("{old}");
        verify(refreshTokenService, never()).revokeAllForUser(any());
    }

    @Test
    void changePasswordStoresNewHashAndRevokesAllRefreshTokens() {
        UUID id = UUID.randomUUID();
        User user = User.builder().email("anna@example.com").passwordHash("{old}").fullName("Anna").build();
        when(users.findById(id)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("OldPassw0rd", "{old}")).thenReturn(true);
        when(passwordEncoder.encode("NewPassw0rd")).thenReturn("{new}");

        service.changePassword(id, new ChangePasswordRequest("OldPassw0rd", "NewPassw0rd"));

        assertThat(user.getPasswordHash()).isEqualTo("{new}");
        verify(refreshTokenService).revokeAllForUser(id);
    }

    private static RegisterRequest request(String email) {
        return new RegisterRequest(email, "Passw0rd!x", " Anna ", null, null);
    }
}
