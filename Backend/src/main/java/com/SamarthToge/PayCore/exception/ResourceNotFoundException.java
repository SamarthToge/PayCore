package com.SamarthToge.PayCore.exception;

/**
 * Thrown when a requested user-scoped domain resource cannot be found.
 */
public class ResourceNotFoundException extends RuntimeException {

    public ResourceNotFoundException(String message) {
        super(message);
    }
}
