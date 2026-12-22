package com.SamarthToge.PayCore.dto;

import com.SamarthToge.PayCore.model.LedgerEntryType;
import com.SamarthToge.PayCore.model.WalletLedgerEntry;
import com.SamarthToge.PayCore.model.WalletOperationType;

import java.time.Instant;
import java.util.UUID;

/**
 * Immutable ledger entry representation returned in wallet history queries.
 */
public record WalletLedgerEntryResponse(
        UUID id,
        UUID walletId,
        UUID transactionGroupId,
        LedgerEntryType entryType,
        WalletOperationType operationType,
        long amountPaise,
        long balanceAfterPaise,
        UUID counterpartyWalletId,
        String externalReference,
        String description,
        Instant createdAt
) {
    public static WalletLedgerEntryResponse from(WalletLedgerEntry entry) {
        return new WalletLedgerEntryResponse(
                entry.getId(),
                entry.getWallet().getId(),
                entry.getTransactionGroupId(),
                entry.getEntryType(),
                entry.getOperationType(),
                entry.getAmountPaise(),
                entry.getBalanceAfterPaise(),
                entry.getCounterpartyWalletId(),
                entry.getExternalReference(),
                entry.getDescription(),
                entry.getCreatedAt()
        );
    }
}
