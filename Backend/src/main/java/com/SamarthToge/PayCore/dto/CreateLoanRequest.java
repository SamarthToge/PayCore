package com.SamarthToge.PayCore.dto;

import com.SamarthToge.PayCore.model.LoanDirection;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

/**
 * Request payload for creating a peer borrow/lend record in integer paise.
 */
public record CreateLoanRequest(
        @NotBlank(message = "Counterparty name is required")
        @Size(max = 120, message = "Counterparty name must be at most 120 characters")
        @Schema(example = "Aarav")
        String counterpartyName,

        @NotNull(message = "Loan direction is required")
        LoanDirection direction,

        @NotBlank(message = "Category is required")
        @Size(max = 80, message = "Category must be at most 80 characters")
        @Schema(example = "Friends")
        String category,

        @Positive(message = "amountPaise must be strictly positive")
        @Schema(example = "50000")
        long amountPaise,

        @Size(max = 255, message = "Remark must be at most 255 characters")
        String remark,

        LocalDate dueDate
) {
}
