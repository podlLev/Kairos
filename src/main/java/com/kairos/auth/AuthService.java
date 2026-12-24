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
import com.kairos.user.UserNotFoundException;
import com.kairos.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final String DEFAULT_TIME_ZONE = "UTC";
    private static final String DEFAULT_LOCALE = "uk";

    private final UserRepository users;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;

    /** Self-registration always creates a regular USER; roles are changed by administrators. */
    @Transactional
    public User register(RegisterRequest request) {
        String email = normalize(request.email());
        if (users.existsByEmailIgnoreCase(email)) {
            throw new EmailAlreadyExistsException();
        }
        User user = User.builder()
                .email(email)
                .passwordHash(passwordEncoder.encode(request.password()))
                .fullName(request.fullName().trim())
                .timeZone(request.timeZone() != null ? request.timeZone() : DEFAULT_TIME_ZONE)
                .locale(request.locale() != null ? request.locale() : DEFAULT_LOCALE)
                .role(Role.USER)
                .build();
        try {
            return users.saveAndFlush(user);
        } catch (DataIntegrityViolationException e) {
            // Lost a race with a concurrent registration of the same e-mail.
            throw new EmailAlreadyExistsException();
        }
    }

    @Transactional
    public TokenResponse login(LoginRequest request) {
        String email = normalize(request.email());
        try {
            authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(email, request.password()));
        } catch (AuthenticationException e) {
            throw new InvalidCredentialsException();
        }
        User user = users.findByEmailIgnoreCase(email).orElseThrow(InvalidCredentialsException::new);
        return tokens(user, refreshTokenService.issue(user));
    }

    public TokenResponse refresh(String rawRefreshToken) {
        RefreshTokenService.Rotation rotation = refreshTokenService.rotate(rawRefreshToken);
        return tokens(rotation.user(), rotation.refreshToken());
    }

    public void logout(String rawRefreshToken) {
        refreshTokenService.revoke(rawRefreshToken);
    }

    /** Changes the password and signs the user out everywhere by revoking all refresh tokens. */
    @Transactional
    public void changePassword(UUID userId, ChangePasswordRequest request) {
        User user = users.findById(userId).orElseThrow(UserNotFoundException::new);
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        refreshTokenService.revokeAllForUser(userId);
    }

    private TokenResponse tokens(User user, String refreshToken) {
        AccessToken accessToken = jwtService.issueAccessToken(user);
        return TokenResponse.bearer(accessToken.value(), refreshToken, accessToken.expiresInSeconds());
    }

    private static String normalize(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
