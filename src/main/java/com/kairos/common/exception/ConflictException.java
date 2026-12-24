package com.kairos.common.exception;

/** The request conflicts with the current state, e.g. a duplicate unique value (HTTP 409). */
public class ConflictException extends RuntimeException {

    public ConflictException(String message) {
        super(message);
    }
}
