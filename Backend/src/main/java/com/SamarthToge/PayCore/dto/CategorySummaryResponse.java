package com.SamarthToge.PayCore.dto;

import com.SamarthToge.PayCore.model.TransactionType;

/**
 * Category-level cashflow aggregate for a dashboard period in integer paise.
 */
public record CategorySummaryResponse(
        String categoryName,
        TransactionType type,
        long totalAmountPaise,
        long transactionCount
) {
}
