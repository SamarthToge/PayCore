package com.SamarthToge.PayCore.service;

import com.SamarthToge.PayCore.cache.DashboardCacheStore;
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
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Aggregates accounts, monthly cashflow, category breakdown, goals, and peer loans
 * using cache-aside lookup so cache hits avoid database connections.
 */
@Service
public class DashboardService {

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final GoalRepository goalRepository;
    private final LoanRepository loanRepository;
    private final DashboardCacheStore dashboardCacheStore;
    private final ObjectProvider<MeterRegistry> meterRegistryProvider;
    private final TransactionTemplate readOnlyTx;
    private final Duration cacheTtl;

    public DashboardService(
            AccountRepository accountRepository,
            TransactionRepository transactionRepository,
            GoalRepository goalRepository,
            LoanRepository loanRepository,
            DashboardCacheStore dashboardCacheStore,
            ObjectProvider<MeterRegistry> meterRegistryProvider,
            PlatformTransactionManager transactionManager,
            @Value("${paycore.dashboard-cache.ttl-seconds:300}") long cacheTtlSeconds
    ) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.goalRepository = goalRepository;
        this.loanRepository = loanRepository;
        this.dashboardCacheStore = dashboardCacheStore;
        this.meterRegistryProvider = meterRegistryProvider;
        this.readOnlyTx = new TransactionTemplate(transactionManager);
        this.readOnlyTx.setReadOnly(true);
        this.cacheTtl = Duration.ofSeconds(Math.max(1L, cacheTtlSeconds));
    }

    public DashboardSummaryResponse getSummary(UUID userId, YearMonth requestedMonth) {
        YearMonth month = requestedMonth != null ? requestedMonth : YearMonth.now(ZoneOffset.UTC);

        Optional<DashboardSummaryResponse> cached = dashboardCacheStore.get(userId, month);
        if (cached.isPresent()) {
            recordCacheMetric("hit");
            return cached.get();
        }

        recordCacheMetric("miss");
        DashboardSummaryResponse computed = readOnlyTx.execute(status -> computeSummary(userId, month));
        if (computed != null) {
            dashboardCacheStore.put(userId, month, computed, cacheTtl);
        }
        return computed;
    }

    private DashboardSummaryResponse computeSummary(UUID userId, YearMonth month) {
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

    private void recordCacheMetric(String result) {
        MeterRegistry registry = meterRegistryProvider.getIfAvailable();
        if (registry != null) {
            registry.counter("paycore.dashboard.cache", "result", result).increment();
        }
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
