package com.SamarthToge.PayCore.dto;

import com.SamarthToge.PayCore.model.Transaction;
import com.SamarthToge.PayCore.model.TransactionType;

import java.time.Instant;
import java.util.UUID;

/**
 * Response representation of a recorded personal finance transaction.
 */
public record TransactionResponse(
        UUID id,
        UUID accountId,
        String accountName,
        TransactionType type,
        String categoryName,
        long amountPaise,
        String description,
        Instant occurredAt,
        Instant createdAt,
        Instant updatedAt
) {
    public static TransactionResponse from(Transaction transaction) {
        return new TransactionResponse(
                transaction.getId(),
                transaction.getAccount().getId(),
                transaction.getAccount().getName(),
                transaction.getType(),
                transaction.getCategoryName(),
                transaction.getAmountPaise(),
                transaction.getDescription(),
                transaction.getOccurredAt(),
                transaction.getCreatedAt(),
                transaction.getUpdatedAt()
        );
    }
}
