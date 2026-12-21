package com.SamarthToge.PayCore.dto;

import com.SamarthToge.PayCore.model.TransactionType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;

/**
 * Request payload for updating an existing personal finance transaction.
 */
public record UpdateTransactionRequest(
        @NotNull(message = "Transaction type is required")
        TransactionType type,

        @NotBlank(message = "Category name is required")
        @Size(max = 80, message = "Category name must be at most 80 characters")
        String categoryName,

        @Positive(message = "amountPaise must be strictly positive")
        @Schema(example = "50000")
        long amountPaise,

        @Size(max = 255, message = "Description must be at most 255 characters")
        String description,

        Instant occurredAt
) {
}
