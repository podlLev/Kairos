package com.kairos.meeting.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** For a confirmed meeting only the title and the description may change. */
public record UpdateMeetingRequest(

        @NotBlank @Size(max = 200)
        String title,

        @Size(max = 5000)
        String description,

        @NotNull @Min(5) @Max(480)
        Integer durationMinutes,

        UUID roomId) {
}
