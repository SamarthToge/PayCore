package com.SamarthToge.PayCore.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload to verify a Razorpay test-mode payment signature and credit the wallet.
 */
public record VerifyTopUpRequest(
        @NotBlank(message = "razorpayOrderId is required")
        @Size(max = 64)
        @Schema(example = "order_test_abc123")
        String razorpayOrderId,

        @NotBlank(message = "razorpayPaymentId is required")
        @Size(max = 64)
        @Schema(example = "pay_test_xyz789")
        String razorpayPaymentId,

        @NotBlank(message = "razorpaySignature is required")
        @Size(max = 128)
        String razorpaySignature
) {
}
