package com.kairos.team.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * {@code moderatorId} is honoured only for administrators; a moderator who creates a team
 * always becomes its moderator.
 */
public record CreateTeamRequest(

        @NotBlank @Size(max = 100)
        String name,

        @Size(max = 500)
        String description,

        UUID moderatorId) {
}
