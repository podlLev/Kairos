package com.kairos.user.dto;

import com.kairos.user.Role;

import java.time.Instant;
import java.util.UUID;

/** Full view of a user. Never contains the password hash. */
public record UserResponse(
        UUID id,
        String email,
        String fullName,
        Role role,
        String timeZone,
        String locale,
        boolean enabled,
        UUID teamId,
        Instant createdAt) {
}
