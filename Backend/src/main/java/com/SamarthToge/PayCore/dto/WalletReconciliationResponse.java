package com.SamarthToge.PayCore.dto;

import java.time.Instant;
import java.util.List;

/**
 * Global closed-loop wallet and double-entry ledger reconciliation report.
 */
public record WalletReconciliationResponse(
        boolean balanced,
        long totalWalletBalancesPaise,
        long totalTopUpCreditsPaise,
        long totalP2PDebitsPaise,
        long totalP2PCreditsPaise,
        long closedLoopDriftPaise,
        long p2pImbalancePaise,
        int walletCount,
        int mismatchedWalletsCount,
        List<WalletReconciliationItem> wallets,
        Instant auditedAt
) {
}
