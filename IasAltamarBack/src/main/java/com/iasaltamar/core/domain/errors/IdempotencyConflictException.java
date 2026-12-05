package com.iasaltamar.core.domain.errors;

/**
 * The Idempotency-Key was already used by the client with a different request body.
 */
public class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException() {
        super("The idempotency key was already used with a different request");
    }
}
