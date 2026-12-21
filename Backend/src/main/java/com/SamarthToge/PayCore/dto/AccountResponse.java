package com.SamarthToge.PayCore.dto;

import com.SamarthToge.PayCore.model.Account;

import java.time.Instant;
import java.util.UUID;

/**
 * Response representation of a user-owned financial account.
 */
public record AccountResponse(
        UUID id,
        String name,
        String accountType,
        long balancePaise,
        Instant createdAt,
        Instant updatedAt
) {
    public static AccountResponse from(Account account) {
        return new AccountResponse(
                account.getId(),
                account.getName(),
                account.getAccountType(),
                account.getBalancePaise(),
                account.getCreatedAt(),
                account.getUpdatedAt()
        );
    }
}
