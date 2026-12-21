package com.SamarthToge.PayCore.dto;

import java.util.List;

/**
 * Aggregated personal finance overview for the authenticated user.
 */
public record DashboardSummaryResponse(
        String month,
        long totalBalancePaise,
        long monthlyIncomePaise,
        long monthlyExpensePaise,
        long netMonthlyCashflowPaise,
        long totalGoalTargetPaise,
        long totalGoalSavedPaise,
        int activeGoalsCount,
        long totalLentOutstandingPaise,
        long totalBorrowedOutstandingPaise,
        int activeLoansCount,
        List<AccountResponse> accounts,
        List<CategorySummaryResponse> categoryBreakdown
) {
}
