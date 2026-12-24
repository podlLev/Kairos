package com.kairos.user.dto;

import java.util.UUID;

/** Short view of a user, embedded in other responses (e.g. the moderator of a team). */
public record UserSummary(UUID id, String fullName, String email) {
}
