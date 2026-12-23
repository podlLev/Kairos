package com.kairos.auth.exception;

/** Deliberately vague: it must not reveal whether the e-mail exists. */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Invalid e-mail or password");
    }
}
