package com.SamarthToge.PayCore.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Request payload to initiate a Razorpay test-mode wallet top-up order.
 */
public record CreateTopUpOrderRequest(
        @Positive(message = "amountPaise must be strictly positive")
        @Schema(example = "50000", description = "Top-up amount in integer paise")
        long amountPaise,

        @Size(min = 3, max = 3, message = "Currency must be a 3-letter ISO code")
        @Schema(example = "INR", defaultValue = "INR")
        String currency
) {
}
