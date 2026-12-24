package com.kairos.team.dto;

import com.kairos.user.dto.UserSummary;

import java.time.Instant;
import java.util.UUID;

public record TeamResponse(UUID id, String name, String description, UserSummary moderator, Instant createdAt) {
}
