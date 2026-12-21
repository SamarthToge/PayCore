package com.SamarthToge.PayCore.model;

/**
 * Lifecycle status shared across goals, loans, and recurring schedules.
 */
public enum RecordStatus {
    ACTIVE,
    COMPLETED,
    SETTLED,
    PAUSED,
    CANCELLED
}
