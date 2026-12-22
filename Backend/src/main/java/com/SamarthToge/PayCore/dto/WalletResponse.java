package com.SamarthToge.PayCore.dto;

import com.SamarthToge.PayCore.model.Wallet;
import com.SamarthToge.PayCore.model.WalletStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * Response representation of a user's closed-loop wallet.
 */
public record WalletResponse(
        UUID id,
        UUID userId,
        String walletNumber,
        long balancePaise,
        String currency,
        WalletStatus status,
        Instant createdAt,
        Instant updatedAt
) {
    public static WalletResponse from(Wallet wallet) {
        return new WalletResponse(
                wallet.getId(),
                wallet.getUserId(),
                wallet.getWalletNumber(),
                wallet.getBalancePaise(),
                wallet.getCurrency(),
                wallet.getStatus(),
                wallet.getCreatedAt(),
                wallet.getUpdatedAt()
        );
    }
}
