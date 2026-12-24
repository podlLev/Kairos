package com.kairos.team.dto;

import java.util.UUID;

/** A null {@code moderatorId} removes the current moderator. */
public record AssignModeratorRequest(UUID moderatorId) {
}
