package com.kairos.security;

import com.kairos.user.Role;
import com.kairos.user.User;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-unit-test-secret-1234567890";

    private final JwtConfig config = new JwtConfig();
    private final JwtProperties properties = properties(SECRET);
    private final JwtService service = new JwtService(config.jwtEncoder(properties), properties, Clock.systemUTC());
    private final JwtDecoder decoder = config.jwtDecoder(properties);

    @Test
    void issuedTokenCarriesUserIdEmailAndRole() {
        UUID id = UUID.randomUUID();
        AccessToken token = service.issueAccessToken(user(id, Role.MODERATOR));

        Jwt jwt = decoder.decode(token.value());

        assertThat(jwt.getSubject()).isEqualTo(id.toString());
        assertThat(jwt.<String>getClaim("email")).isEqualTo("moderator@example.com");
        assertThat(jwt.<String>getClaim(JwtConfig.ROLE_CLAIM)).isEqualTo("MODERATOR");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo("kairos-test");
        assertThat(token.expiresInSeconds()).isEqualTo(900);
    }

    @Test
    void rejectsTokenSignedWithAnotherKey() {
        JwtProperties other = properties("another-secret-another-secret-another-12345");
        JwtService otherService = new JwtService(config.jwtEncoder(other), other, Clock.systemUTC());
        AccessToken forged = otherService.issueAccessToken(user(UUID.randomUUID(), Role.ADMIN));

        assertThatThrownBy(() -> decoder.decode(forged.value())).isInstanceOf(JwtException.class);
    }

    @Test
    void rejectsTokenFromAnotherIssuer() {
        JwtProperties other = new JwtProperties(SECRET, "somebody-else", Duration.ofMinutes(15), Duration.ofDays(7));
        JwtService otherService = new JwtService(config.jwtEncoder(other), other, Clock.systemUTC());
        AccessToken token = otherService.issueAccessToken(user(UUID.randomUUID(), Role.USER));

        assertThatThrownBy(() -> decoder.decode(token.value())).isInstanceOf(JwtException.class);
    }

    @Test
    void refusesTooShortSecret() {
        JwtProperties weak = properties("short-secret");

        assertThatThrownBy(() -> config.jwtDecoder(weak)).isInstanceOf(IllegalStateException.class);
    }

    private static JwtProperties properties(String secret) {
        return new JwtProperties(secret, "kairos-test", Duration.ofMinutes(15), Duration.ofDays(7));
    }

    private static User user(UUID id, Role role) {
        User user = User.builder()
                .email(role.name().toLowerCase() + "@example.com")
                .passwordHash("{noop}x")
                .fullName("Test")
                .role(role)
                .build();
        ReflectionTestUtils.setField(user, "id", id);
        return user;
    }
}
