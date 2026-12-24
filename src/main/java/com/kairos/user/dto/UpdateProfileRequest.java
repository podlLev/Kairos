package com.kairos.user.dto;

import com.kairos.common.validation.ValidTimeZone;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Fields a user may change on their own profile. */
public record UpdateProfileRequest(

        @NotBlank @Size(max = 150)
        String fullName,

        @NotBlank @ValidTimeZone
        String timeZone,

        @NotBlank @Pattern(regexp = "uk|en", message = "Locale must be 'uk' or 'en'")
        String locale) {
}
