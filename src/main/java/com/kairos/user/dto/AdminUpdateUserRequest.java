package com.kairos.user.dto;

import com.kairos.common.validation.ValidTimeZone;
import com.kairos.user.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Fields an administrator may change on any account, including role and the enabled flag. */
public record AdminUpdateUserRequest(

        @NotBlank @Size(max = 150)
        String fullName,

        @NotBlank @ValidTimeZone
        String timeZone,

        @NotBlank @Pattern(regexp = "uk|en", message = "Locale must be 'uk' or 'en'")
        String locale,

        @NotNull
        Role role,

        @NotNull
        Boolean enabled) {
}
