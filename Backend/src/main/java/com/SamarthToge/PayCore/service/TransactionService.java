package com.SamarthToge.PayCore.service;

import com.SamarthToge.PayCore.cache.DashboardCacheStore;
import com.SamarthToge.PayCore.dto.CreateTransactionRequest;
import com.SamarthToge.PayCore.dto.TransactionResponse;
import com.SamarthToge.PayCore.dto.UpdateTransactionRequest;
import com.SamarthToge.PayCore.exception.InsufficientBalanceException;
import com.SamarthToge.PayCore.exception.ResourceNotFoundException;
import com.SamarthToge.PayCore.model.Account;
import com.SamarthToge.PayCore.model.Transaction;
import com.SamarthToge.PayCore.model.TransactionType;
import com.SamarthToge.PayCore.observability.Audited;
import com.SamarthToge.PayCore.repository.AccountRepository;
import com.SamarthToge.PayCore.repository.TransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Orchestrates Phase 1 income/expense/transfer transactions and keeps account balances consistent.
 */
@Service
@RequiredArgsConstructor
public class TransactionService {

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final DashboardCacheStore dashboardCacheStore;

    @Audited(action = "CREATE_TRANSACTION")
    @Transactional
    public TransactionResponse createTransaction(UUID userId, CreateTransactionRequest request) {
        Account account = accountRepository.findByIdAndUserId(request.accountId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + request.accountId()));

        applyBalanceEffect(account, request.type(), request.amountPaise());

        if (request.type() == TransactionType.TRANSFER && request.targetAccountId() != null) {
            if (request.targetAccountId().equals(account.getId())) {
                throw new IllegalArgumentException("Source and target accounts must differ for a transfer");
            }
            Account targetAccount = accountRepository.findByIdAndUserId(request.targetAccountId(), userId)
                    .orElseThrow(() -> new ResourceNotFoundException("Target account not found: " + request.targetAccountId()));
            targetAccount.credit(request.amountPaise());
        }

        Transaction transaction = Transaction.builder()
                .userId(userId)
                .account(account)
                .type(request.type())
                .categoryName(request.categoryName().trim())
                .amountPaise(request.amountPaise())
                .description(request.description() == null ? null : request.description().trim())
                .occurredAt(request.occurredAt() != null ? request.occurredAt() : Instant.now())
                .build();

        TransactionResponse saved = TransactionResponse.from(transactionRepository.save(transaction));
        dashboardCacheStore.evictUser(userId);
        return saved;
    }

    @Transactional(readOnly = true)
    public List<TransactionResponse> listTransactions(UUID userId, String category, TransactionType type) {
        List<Transaction> results;
        if (category != null && !category.isBlank()) {
            String trimmedCategory = category.trim();
            results = transactionRepository.findByUserIdAndCategoryNameIgnoreCaseOrderByOccurredAtDesc(userId, trimmedCategory);
            if (type != null) {
                results = results.stream().filter(tx -> tx.getType() == type).toList();
            }
        } else if (type != null) {
            results = transactionRepository.findByUserIdAndTypeOrderByOccurredAtDesc(userId, type);
        } else {
            results = transactionRepository.findByUserIdOrderByOccurredAtDesc(userId);
        }
        return results.stream().map(TransactionResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public TransactionResponse getTransaction(UUID userId, UUID transactionId) {
        Transaction transaction = transactionRepository.findByIdAndUserId(transactionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found: " + transactionId));
        return TransactionResponse.from(transaction);
    }

    @Transactional
    public TransactionResponse updateTransaction(UUID userId, UUID transactionId, UpdateTransactionRequest request) {
        Transaction transaction = transactionRepository.findByIdAndUserId(transactionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found: " + transactionId));

        Account account = transaction.getAccount();
        reverseBalanceEffect(account, transaction.getType(), transaction.getAmountPaise());
        applyBalanceEffect(account, request.type(), request.amountPaise());

        transaction.setType(request.type());
        transaction.setCategoryName(request.categoryName().trim());
        transaction.setAmountPaise(request.amountPaise());
        transaction.setDescription(request.description() == null ? null : request.description().trim());
        if (request.occurredAt() != null) {
            transaction.setOccurredAt(request.occurredAt());
        }

        TransactionResponse updated = TransactionResponse.from(transactionRepository.save(transaction));
        dashboardCacheStore.evictUser(userId);
        return updated;
    }

    @Audited(action = "DELETE_TRANSACTION")
    @Transactional
    public void deleteTransaction(UUID userId, UUID transactionId) {
        Transaction transaction = transactionRepository.findByIdAndUserId(transactionId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Transaction not found: " + transactionId));

        reverseBalanceEffect(transaction.getAccount(), transaction.getType(), transaction.getAmountPaise());
        transactionRepository.delete(transaction);
        dashboardCacheStore.evictUser(userId);
    }

    private void applyBalanceEffect(Account account, TransactionType type, long amountPaise) {
        switch (type) {
            case INCOME -> account.credit(amountPaise);
            case EXPENSE, TRANSFER -> debitSafely(account, amountPaise);
        }
    }

    private void reverseBalanceEffect(Account account, TransactionType type, long amountPaise) {
        switch (type) {
            case INCOME -> debitSafely(account, amountPaise);
            case EXPENSE, TRANSFER -> account.credit(amountPaise);
        }
    }

    private void debitSafely(Account account, long amountPaise) {
        try {
            account.debit(amountPaise);
        } catch (IllegalStateException ex) {
            throw new InsufficientBalanceException(ex.getMessage());
        }
    }
}
