package com.SamarthToge.PayCore.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Request payload for creating a savings goal in integer paise.
 */
public record CreateGoalRequest(
        @NotBlank(message = "Goal title is required")
        @Size(max = 120, message = "Goal title must be at most 120 characters")
        @Schema(example = "Emergency Fund")
        String title,

        @NotBlank(message = "Goal category is required")
        @Size(max = 80, message = "Goal category must be at most 80 characters")
        @Schema(example = "Savings")
        String category,

        @Positive(message = "targetAmountPaise must be strictly positive")
        @Schema(example = "1000000")
        long targetAmountPaise,

        @PositiveOrZero(message = "initialSavedAmountPaise must be zero or positive")
        @Schema(example = "100000")
        Long initialSavedAmountPaise,

        @Size(max = 255, message = "Remark must be at most 255 characters")
        String remark,

        LocalDate targetDate
) {
}
