package com.SamarthToge.PayCore.dto;

import com.SamarthToge.PayCore.model.Goal;
import com.SamarthToge.PayCore.model.RecordStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Response representation of a user savings goal with computed progress metrics.
 */
public record GoalResponse(
        UUID id,
        String title,
        String category,
        long targetAmountPaise,
        long savedAmountPaise,
        long remainingAmountPaise,
        double progressPercent,
        String remark,
        RecordStatus status,
        LocalDate targetDate,
        Instant createdAt,
        Instant updatedAt
) {
    public static GoalResponse from(Goal goal) {
        long remaining = Math.max(0L, goal.getTargetAmountPaise() - goal.getSavedAmountPaise());
        double progress = goal.getTargetAmountPaise() == 0L
                ? 0.0
                : Math.min(100.0, (goal.getSavedAmountPaise() * 100.0) / goal.getTargetAmountPaise());
        return new GoalResponse(
                goal.getId(),
                goal.getTitle(),
                goal.getCategory(),
                goal.getTargetAmountPaise(),
                goal.getSavedAmountPaise(),
                remaining,
                Math.round(progress * 100.0) / 100.0,
                goal.getRemark(),
                goal.getStatus(),
                goal.getTargetDate(),
                goal.getCreatedAt(),
                goal.getUpdatedAt()
        );
    }
}
