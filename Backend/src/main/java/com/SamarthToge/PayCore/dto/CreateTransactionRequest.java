package com.SamarthToge.PayCore.dto;

import com.SamarthToge.PayCore.model.TransactionType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

/**
 * Request payload for recording a personal income, expense, or internal transfer transaction.
 */
public record CreateTransactionRequest(
        @NotNull(message = "accountId is required")
        UUID accountId,

        @Schema(description = "Optional destination account ID when type is TRANSFER")
        UUID targetAccountId,

        @NotNull(message = "Transaction type is required")
        TransactionType type,

        @NotBlank(message = "Category name is required")
        @Size(max = 80, message = "Category name must be at most 80 characters")
        @Schema(example = "Groceries")
        String categoryName,

        @Positive(message = "amountPaise must be strictly positive")
        @Schema(example = "45000", description = "Transaction amount in integer paise")
        long amountPaise,

        @Size(max = 255, message = "Description must be at most 255 characters")
        @Schema(example = "Weekly market groceries")
        String description,

        @Schema(description = "UTC timestamp when the transaction occurred; defaults to now")
        Instant occurredAt
) {
}
