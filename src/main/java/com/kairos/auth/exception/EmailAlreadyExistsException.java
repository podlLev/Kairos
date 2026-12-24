package com.kairos.auth.exception;

import com.kairos.common.exception.ConflictException;

public class EmailAlreadyExistsException extends ConflictException {

    public EmailAlreadyExistsException() {
        super("A user with this e-mail is already registered");
    }
}
