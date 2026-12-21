package com.SamarthToge.PayCore.dto;

import com.SamarthToge.PayCore.model.RecordStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Partial update payload for recording a loan repayment or updating loan metadata.
 */
public record UpdateLoanRequest(
        @Positive(message = "paymentPaise must be strictly positive")
        @Schema(description = "Optional repayment amount in paise to settle against remaining balance")
        Long paymentPaise,

        @Size(max = 80, message = "Category must be at most 80 characters")
        String category,

        @Size(max = 255, message = "Remark must be at most 255 characters")
        String remark,

        RecordStatus status,

        LocalDate dueDate
) {
}
