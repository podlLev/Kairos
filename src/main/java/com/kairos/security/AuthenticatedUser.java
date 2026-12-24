package com.kairos.security;

import com.kairos.user.Role;
import org.springframework.security.oauth2.jwt.Jwt;

import java.util.UUID;

/** The caller of the current request, taken from the validated access token. */
public record AuthenticatedUser(UUID id, Role role) {

    public static AuthenticatedUser from(Jwt jwt) {
        return new AuthenticatedUser(
                UUID.fromString(jwt.getSubject()),
                Role.valueOf(jwt.getClaimAsString(JwtConfig.ROLE_CLAIM)));
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }
}
