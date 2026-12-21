package com.SamarthToge.PayCore.service;

import com.SamarthToge.PayCore.dto.AccountResponse;
import com.SamarthToge.PayCore.dto.CategorySummaryResponse;
import com.SamarthToge.PayCore.dto.DashboardSummaryResponse;
import com.SamarthToge.PayCore.model.Account;
import com.SamarthToge.PayCore.model.Goal;
import com.SamarthToge.PayCore.model.Loan;
import com.SamarthToge.PayCore.model.LoanDirection;
import com.SamarthToge.PayCore.model.RecordStatus;
import com.SamarthToge.PayCore.model.Transaction;
import com.SamarthToge.PayCore.model.TransactionType;
import com.SamarthToge.PayCore.repository.AccountRepository;
import com.SamarthToge.PayCore.repository.GoalRepository;
import com.SamarthToge.PayCore.repository.LoanRepository;
import com.SamarthToge.PayCore.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Aggregates accounts, monthly cashflow, category breakdown, goals, and peer loans for the dashboard.
 */
@Service
@RequiredArgsConstructor
public class DashboardService {

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final GoalRepository goalRepository;
    private final LoanRepository loanRepository;

    @Transactional(readOnly = true)
    public DashboardSummaryResponse getSummary(UUID userId, YearMonth requestedMonth) {
        YearMonth month = requestedMonth != null ? requestedMonth : YearMonth.now(ZoneOffset.UTC);
        Instant start = month.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant end = month.plusMonths(1).atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant();

        List<Account> accounts = accountRepository.findByUserIdOrderByCreatedAtAsc(userId);
        long totalBalancePaise = accounts.stream().mapToLong(Account::getBalancePaise).sum();

        List<Transaction> monthlyTxs = transactionRepository
                .findByUserIdAndOccurredAtBetweenOrderByOccurredAtDesc(userId, start, end);

        long monthlyIncomePaise = 0L;
        long monthlyExpensePaise = 0L;
        Map<CategoryKey, CategoryAccumulator> breakdownMap = new LinkedHashMap<>();

        for (Transaction tx : monthlyTxs) {
            if (tx.getType() == TransactionType.INCOME) {
                monthlyIncomePaise += tx.getAmountPaise();
            } else if (tx.getType() == TransactionType.EXPENSE) {
                monthlyExpensePaise += tx.getAmountPaise();
            }

            CategoryKey key = new CategoryKey(tx.getCategoryName(), tx.getType());
            breakdownMap.computeIfAbsent(key, k -> new CategoryAccumulator())
                    .add(tx.getAmountPaise());
        }

        List<CategorySummaryResponse> categoryBreakdown = breakdownMap.entrySet().stream()
                .map(entry -> new CategorySummaryResponse(
                        entry.getKey().categoryName(),
                        entry.getKey().type(),
                        entry.getValue().totalAmountPaise,
                        entry.getValue().count
                ))
                .sorted(Comparator.comparingLong(CategorySummaryResponse::totalAmountPaise).reversed())
                .toList();

        List<Goal> goals = goalRepository.findByUserIdOrderByCreatedAtDesc(userId);
        long totalGoalTargetPaise = 0L;
        long totalGoalSavedPaise = 0L;
        int activeGoalsCount = 0;
        for (Goal goal : goals) {
            if (goal.getStatus() != RecordStatus.CANCELLED) {
                totalGoalTargetPaise += goal.getTargetAmountPaise();
                totalGoalSavedPaise += goal.getSavedAmountPaise();
            }
            if (goal.getStatus() == RecordStatus.ACTIVE) {
                activeGoalsCount++;
            }
        }

        List<Loan> loans = loanRepository.findByUserIdOrderByCreatedAtDesc(userId);
        long totalLentOutstandingPaise = 0L;
        long totalBorrowedOutstandingPaise = 0L;
        int activeLoansCount = 0;
        for (Loan loan : loans) {
            if (loan.getStatus() == RecordStatus.ACTIVE) {
                activeLoansCount++;
                long outstanding = Math.max(0L, loan.getAmountPaise() - loan.getSettledAmountPaise());
                if (loan.getDirection() == LoanDirection.LENT) {
                    totalLentOutstandingPaise += outstanding;
                } else {
                    totalBorrowedOutstandingPaise += outstanding;
                }
            }
        }

        return new DashboardSummaryResponse(
                month.toString(),
                totalBalancePaise,
                monthlyIncomePaise,
                monthlyExpensePaise,
                monthlyIncomePaise - monthlyExpensePaise,
                totalGoalTargetPaise,
                totalGoalSavedPaise,
                activeGoalsCount,
                totalLentOutstandingPaise,
                totalBorrowedOutstandingPaise,
                activeLoansCount,
                accounts.stream().map(AccountResponse::from).toList(),
                categoryBreakdown
        );
    }

    private record CategoryKey(String categoryName, TransactionType type) {
    }

    private static final class CategoryAccumulator {
        private long totalAmountPaise;
        private long count;

        void add(long amountPaise) {
            this.totalAmountPaise += amountPaise;
            this.count++;
        }
    }
}
