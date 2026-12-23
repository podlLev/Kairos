package com.kairos.auth.exception;

public class EmailAlreadyExistsException extends RuntimeException {

    public EmailAlreadyExistsException() {
        super("A user with this e-mail is already registered");
    }
}
