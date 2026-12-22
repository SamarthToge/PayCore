package com.SamarthToge.PayCore.model;

/**
 * Processing lifecycle of an idempotency claim record.
 */
public enum IdempotencyStatus {
    IN_PROGRESS,
    COMPLETED,
    FAILED
}
