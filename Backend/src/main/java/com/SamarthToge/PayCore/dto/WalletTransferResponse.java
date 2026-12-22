package com.SamarthToge.PayCore.dto;

import java.time.Instant;
import java.util.UUID;

/**
 * Result of an atomic double-entry P2P wallet transfer.
 */
public record WalletTransferResponse(
        UUID transactionGroupId,
        UUID senderWalletId,
        UUID recipientWalletId,
        long amountPaise,
        long senderBalanceAfterPaise,
        String description,
        Instant completedAt
) {
}
