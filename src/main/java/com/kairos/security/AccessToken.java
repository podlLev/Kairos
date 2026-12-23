package com.kairos.security;

/** A signed access token together with its lifetime in seconds. */
public record AccessToken(String value, long expiresInSeconds) {
}
