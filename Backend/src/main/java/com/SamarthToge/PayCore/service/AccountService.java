package com.SamarthToge.PayCore.service;

import com.SamarthToge.PayCore.cache.DashboardCacheStore;
import com.SamarthToge.PayCore.dto.AccountResponse;
import com.SamarthToge.PayCore.dto.CreateAccountRequest;
import com.SamarthToge.PayCore.exception.ResourceNotFoundException;
import com.SamarthToge.PayCore.model.Account;
import com.SamarthToge.PayCore.repository.AccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Manages user-owned personal finance accounts and integer-paise balances.
 */
@Service
@RequiredArgsConstructor
public class AccountService {

    private final AccountRepository accountRepository;
    private final DashboardCacheStore dashboardCacheStore;

    @Transactional
    public AccountResponse createAccount(UUID userId, CreateAccountRequest request) {
        String normalizedType = (request.accountType() == null || request.accountType().isBlank())
                ? "BANK"
                : request.accountType().trim().toUpperCase();

        Account account = Account.builder()
                .userId(userId)
                .name(request.name().trim())
                .accountType(normalizedType)
                .balancePaise(request.initialBalancePaise())
                .build();

        AccountResponse saved = AccountResponse.from(accountRepository.save(account));
        dashboardCacheStore.evictUser(userId);
        return saved;
    }

    @Transactional(readOnly = true)
    public List<AccountResponse> getAccounts(UUID userId) {
        return accountRepository.findByUserIdOrderByCreatedAtAsc(userId).stream()
                .map(AccountResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public AccountResponse getAccount(UUID userId, UUID accountId) {
        Account account = accountRepository.findByIdAndUserId(accountId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found: " + accountId));
        return AccountResponse.from(account);
    }
}
