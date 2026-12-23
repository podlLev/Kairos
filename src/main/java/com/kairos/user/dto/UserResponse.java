package com.kairos.user.dto;

import com.kairos.user.Role;

import java.util.UUID;

/** Public view of a user. Never contains the password hash. */
public record UserResponse(
        UUID id,
        String email,
        String fullName,
        Role role,
        String timeZone,
        String locale) {
}
