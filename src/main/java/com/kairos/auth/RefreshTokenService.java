package com.kairos.auth;

import com.kairos.auth.exception.InvalidRefreshTokenException;
import com.kairos.security.JwtProperties;
import com.kairos.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;

/**
 * Opaque, rotating refresh tokens. Every use of a token revokes it and issues a new one.
 * Presenting an already revoked token is treated as theft and revokes all tokens of that user.
 */
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final RefreshTokenRepository repository;
    private final JwtProperties properties;
    private final Clock clock;

    /** The user a token was rotated for, plus the replacement token (raw value, shown only once). */
    public record Rotation(User user, String refreshToken) {
    }

    @Transactional
    public String issue(User user) {
        String raw = generateRawToken();
        repository.save(RefreshToken.builder()
                .user(user)
                .tokenHash(TokenHasher.sha256Hex(raw))
                .expiresAt(clock.instant().plus(properties.refreshTokenTtl()))
                .build());
        return raw;
    }

    /**
     * The reuse-detection revocation must be committed even though an exception is thrown,
     * hence {@code noRollbackFor}.
     */
    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public Rotation rotate(String rawToken) {
        Instant now = clock.instant();
        RefreshToken token = repository.findByTokenHash(TokenHasher.sha256Hex(rawToken))
                .orElseThrow(InvalidRefreshTokenException::new);

        if (token.isRevoked()) {
            repository.revokeAllForUser(token.getUser().getId(), now);
            throw new InvalidRefreshTokenException();
        }
        if (token.isExpired(now) || !token.getUser().isEnabled()) {
            throw new InvalidRefreshTokenException();
        }

        token.setRevokedAt(now);
        User user = token.getUser();
        return new Rotation(user, issue(user));
    }

    /** Idempotent: unknown or already revoked tokens are ignored. */
    @Transactional
    public void revoke(String rawToken) {
        repository.findByTokenHash(TokenHasher.sha256Hex(rawToken))
                .filter(token -> !token.isRevoked())
                .ifPresent(token -> token.setRevokedAt(clock.instant()));
    }

    /** Signs the user out on every device. */
    @Transactional
    public void revokeAllForUser(UUID userId) {
        repository.revokeAllForUser(userId, clock.instant());
    }

    private static String generateRawToken() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
