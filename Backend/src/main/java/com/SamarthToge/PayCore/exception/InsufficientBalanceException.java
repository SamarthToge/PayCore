package com.SamarthToge.PayCore.exception;

/**
 * Thrown when a debit or reversal would violate non-negative balance invariants.
 */
public class InsufficientBalanceException extends RuntimeException {

    public InsufficientBalanceException(String message) {
        super(message);
    }
}
