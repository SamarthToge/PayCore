package com.SamarthToge.PayCore.exception;

/**
 * Thrown when an idempotent operation conflicts with an existing claim or payload hash.
 */
public class IdempotencyConflictException extends RuntimeException {

    public IdempotencyConflictException(String message) {
        super(message);
    }
}
