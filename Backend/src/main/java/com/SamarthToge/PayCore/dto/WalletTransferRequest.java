package com.SamarthToge.PayCore.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Request payload for an atomic peer-to-peer internal wallet transfer.
 */
public record WalletTransferRequest(
        @NotNull(message = "recipientUserId is required")
        UUID recipientUserId,

        @Positive(message = "amountPaise must be strictly positive")
        @Schema(example = "25000", description = "Transfer amount in integer paise")
        long amountPaise,

        @Size(max = 255, message = "Description must be at most 255 characters")
        @Schema(example = "Dinner split settlement")
        String description
) {
}
