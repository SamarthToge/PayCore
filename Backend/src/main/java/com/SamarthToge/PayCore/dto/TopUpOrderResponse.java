package com.SamarthToge.PayCore.dto;

import com.SamarthToge.PayCore.model.TopUpOrderStatus;
import com.SamarthToge.PayCore.model.WalletTopUpOrder;

import java.time.Instant;
import java.util.UUID;

/**
 * Razorpay test-mode order response returned before checkout confirmation.
 */
public record TopUpOrderResponse(
        UUID id,
        String razorpayOrderId,
        String razorpayKeyId,
        long amountPaise,
        String currency,
        TopUpOrderStatus status,
        boolean testMode,
        Instant createdAt
) {
    public static TopUpOrderResponse from(WalletTopUpOrder order, String keyId, boolean testMode) {
        return new TopUpOrderResponse(
                order.getId(),
                order.getRazorpayOrderId(),
                keyId,
                order.getAmountPaise(),
                order.getCurrency(),
                order.getStatus(),
                testMode,
                order.getCreatedAt()
        );
    }
}
