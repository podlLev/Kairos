package com.kairos.meeting.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Set;
import java.util.UUID;

/**
 * Creates a draft meeting. The creator is the organizer and is added as an accepted participant.
 * An e-mail that belongs to a registered user is treated as that user.
 */
public record CreateMeetingRequest(

        @NotBlank @Size(max = 200)
        String title,

        @Size(max = 5000)
        String description,

        @NotNull @Min(5) @Max(480)
        Integer durationMinutes,

        /** Optional meeting room. */
        UUID roomId,

        @Size(max = 49)
        Set<@NotNull UUID> participantUserIds,

        @Size(max = 49)
        Set<@Email @Size(max = 255) String> externalEmails) {
}
