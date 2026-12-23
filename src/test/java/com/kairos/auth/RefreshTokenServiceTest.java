package com.kairos.auth;

import com.kairos.auth.exception.InvalidRefreshTokenException;
import com.kairos.security.JwtProperties;
import com.kairos.user.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {

    private static final Instant NOW = Instant.parse("2030-01-01T12:00:00Z");
    private static final String RAW = "raw-refresh-token";

    @Mock
    private RefreshTokenRepository repository;

    private RefreshTokenService service;
    private User user;

    @BeforeEach
    void setUp() {
        JwtProperties properties = new JwtProperties(
                "unit-test-secret-unit-test-secret-1234567890", "kairos", Duration.ofMinutes(15), Duration.ofDays(7));
        service = new RefreshTokenService(repository, properties, Clock.fixed(NOW, ZoneOffset.UTC));
        user = User.builder().email("anna@example.com").passwordHash("x").fullName("Anna").build();
        ReflectionTestUtils.setField(user, "id", UUID.randomUUID());
    }

    @Test
    void rotateRevokesUsedTokenAndIssuesReplacement() {
        RefreshToken stored = token(NOW.plus(Duration.ofDays(1)), null);
        when(repository.findByTokenHash(TokenHasher.sha256Hex(RAW))).thenReturn(Optional.of(stored));
        when(repository.save(any(RefreshToken.class))).thenAnswer(invocation -> invocation.getArgument(0));

        RefreshTokenService.Rotation rotation = service.rotate(RAW);

        assertThat(stored.getRevokedAt()).isEqualTo(NOW);
        assertThat(rotation.user()).isSameAs(user);
        assertThat(rotation.refreshToken()).isNotBlank().isNotEqualTo(RAW);
    }

    @Test
    void reusingRevokedTokenRevokesAllTokensOfTheUser() {
        RefreshToken stored = token(NOW.plus(Duration.ofDays(1)), NOW.minusSeconds(5));
        when(repository.findByTokenHash(TokenHasher.sha256Hex(RAW))).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> service.rotate(RAW)).isInstanceOf(InvalidRefreshTokenException.class);

        verify(repository).revokeAllForUser(user.getId(), NOW);
        verify(repository, never()).save(any());
    }

    @Test
    void rejectsExpiredToken() {
        RefreshToken stored = token(NOW.minusSeconds(1), null);
        when(repository.findByTokenHash(TokenHasher.sha256Hex(RAW))).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> service.rotate(RAW)).isInstanceOf(InvalidRefreshTokenException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void rejectsUnknownToken() {
        when(repository.findByTokenHash(TokenHasher.sha256Hex(RAW))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.rotate(RAW)).isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void rejectsTokenOfDisabledUser() {
        user.setEnabled(false);
        RefreshToken stored = token(NOW.plus(Duration.ofDays(1)), null);
        when(repository.findByTokenHash(TokenHasher.sha256Hex(RAW))).thenReturn(Optional.of(stored));

        assertThatThrownBy(() -> service.rotate(RAW)).isInstanceOf(InvalidRefreshTokenException.class);
    }

    @Test
    void revokeIsIdempotentForUnknownToken() {
        when(repository.findByTokenHash(TokenHasher.sha256Hex(RAW))).thenReturn(Optional.empty());

        service.revoke(RAW);

        verify(repository, never()).save(any());
    }

    private RefreshToken token(Instant expiresAt, Instant revokedAt) {
        return RefreshToken.builder()
                .user(user)
                .tokenHash(TokenHasher.sha256Hex(RAW))
                .expiresAt(expiresAt)
                .revokedAt(revokedAt)
                .build();
    }
}
