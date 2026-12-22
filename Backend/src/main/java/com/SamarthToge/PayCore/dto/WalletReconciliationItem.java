package com.SamarthToge.PayCore.dto;

import java.util.UUID;

/**
 * Per-wallet audit comparison between persisted wallet balance and net ledger credits minus debits.
 */
public record WalletReconciliationItem(
        UUID walletId,
        UUID userId,
        String walletNumber,
        long walletBalancePaise,
        long ledgerCreditsPaise,
        long ledgerDebitsPaise,
        long ledgerNetPaise,
        boolean matched
) {
}
