package com.SamarthToge.PayCore.repository;

import com.SamarthToge.PayCore.model.LedgerEntryType;
import com.SamarthToge.PayCore.model.WalletLedgerEntry;
import com.SamarthToge.PayCore.model.WalletOperationType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface WalletLedgerEntryRepository extends JpaRepository<WalletLedgerEntry, UUID> {

    List<WalletLedgerEntry> findByWallet_IdOrderByCreatedAtDescIdDesc(UUID walletId);

    List<WalletLedgerEntry> findByTransactionGroupIdOrderByEntryTypeAsc(UUID transactionGroupId);

    @Query("""
            SELECT COALESCE(SUM(e.amountPaise), 0)
            FROM WalletLedgerEntry e
            WHERE e.wallet.id = :walletId AND e.entryType = :entryType
            """)
    long sumAmountByWalletIdAndEntryType(
            @Param("walletId") UUID walletId,
            @Param("entryType") LedgerEntryType entryType
    );

    @Query("""
            SELECT COALESCE(SUM(e.amountPaise), 0)
            FROM WalletLedgerEntry e
            WHERE e.operationType = :operationType AND e.entryType = :entryType
            """)
    long sumAmountByOperationTypeAndEntryType(
            @Param("operationType") WalletOperationType operationType,
            @Param("entryType") LedgerEntryType entryType
    );
}
