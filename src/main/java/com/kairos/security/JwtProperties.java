package com.kairos.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * JWT settings ({@code app.security.jwt.*}). Override the secret in any real deployment,
 * e.g. with the {@code APP_SECURITY_JWT_SECRET} environment variable.
 */
@Validated
@ConfigurationProperties(prefix = "app.security.jwt")
public record JwtProperties(
        @NotBlank @Size(min = 32) @DefaultValue("dev-only-secret-change-me-in-production-0123456789") String secret,
        @NotBlank @DefaultValue("kairos") String issuer,
        @DefaultValue("15m") Duration accessTokenTtl,
        @DefaultValue("7d") Duration refreshTokenTtl) {
}
