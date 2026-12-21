package com.SamarthToge.PayCore.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Request payload for creating a personal finance account with an optional starting balance in paise.
 */
public record CreateAccountRequest(
        @NotBlank(message = "Account name is required")
        @Size(max = 100, message = "Account name must be at most 100 characters")
        @Schema(example = "Primary UPI")
        String name,

        @Size(max = 40, message = "Account type must be at most 40 characters")
        @Schema(example = "UPI", defaultValue = "BANK")
        String accountType,

        @PositiveOrZero(message = "Initial balance must be zero or positive")
        @Schema(example = "150000", description = "Starting balance in integer paise")
        long initialBalancePaise
) {
}
