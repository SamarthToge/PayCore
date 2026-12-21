package com.SamarthToge.PayCore.dto;

import com.SamarthToge.PayCore.model.RecordStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Partial update payload for contributing to or editing a savings goal.
 */
public record UpdateGoalRequest(
        @Size(max = 120, message = "Goal title must be at most 120 characters")
        String title,

        @Size(max = 80, message = "Goal category must be at most 80 characters")
        String category,

        @Positive(message = "targetAmountPaise must be strictly positive")
        Long targetAmountPaise,

        @Positive(message = "contributionPaise must be strictly positive")
        @Schema(description = "Optional amount in paise to allocate toward this goal")
        Long contributionPaise,

        @Size(max = 255, message = "Remark must be at most 255 characters")
        String remark,

        RecordStatus status,

        LocalDate targetDate
) {
}
