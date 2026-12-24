package com.kairos.user.dto;

import com.kairos.common.validation.ValidPassword;
import com.kairos.common.validation.ValidTimeZone;
import com.kairos.user.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Used by administrators to create an account with any role. */
public record CreateUserRequest(

        @NotBlank @Email @Size(max = 255)
        String email,

        @NotBlank @ValidPassword
        String password,

        @NotBlank @Size(max = 150)
        String fullName,

        @NotNull
        Role role,

        /** Optional, defaults to UTC. */
        @ValidTimeZone
        String timeZone,

        /** Optional, defaults to "uk". */
        @Pattern(regexp = "uk|en", message = "Locale must be 'uk' or 'en'")
        String locale) {
}
