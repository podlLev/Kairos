package com.kairos.meeting.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

import java.util.Set;
import java.util.UUID;
import jakarta.validation.constraints.NotNull;

public record AddParticipantsRequest(

        @Size(max = 49)
        Set<@NotNull UUID> userIds,

        @Size(max = 49)
        Set<@Email @Size(max = 255) String> emails) {
}
