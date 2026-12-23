package com.kairos.user;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Settings for the initial administrator ({@code app.bootstrap-admin.*}).
 * The defaults are for local development only: override them, or disable the bootstrap, in production.
 */
@ConfigurationProperties(prefix = "app.bootstrap-admin")
public record BootstrapAdminProperties(
        @DefaultValue("true") boolean enabled,
        @DefaultValue("admin@kairos.local") String email,
        @DefaultValue("Admin12345") String password,
        @DefaultValue("Administrator") String fullName) {
}
