package com.SamarthToge.PayCore.exception;

/**
 * Thrown when payment gateway HMAC-SHA256 signature verification fails.
 */
public class InvalidSignatureException extends RuntimeException {

    public InvalidSignatureException(String message) {
        super(message);
    }
}
