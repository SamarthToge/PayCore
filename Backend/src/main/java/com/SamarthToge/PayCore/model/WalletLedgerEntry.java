package com.SamarthToge.PayCore.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/**
 * Append-only double-entry ledger line for wallet top-ups and P2P transfers.
 */
@Entity
@Table(
        name = "wallet_ledger_entries",
        indexes = {
                @Index(name = "idx_wallet_ledger_wallet_created", columnList = "wallet_id, created_at"),
                @Index(name = "idx_wallet_ledger_tx_group", columnList = "transaction_group_id"),
                @Index(name = "idx_wallet_ledger_ext_ref", columnList = "external_reference")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WalletLedgerEntry extends BaseAuditEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "wallet_id", nullable = false, updatable = false)
    private Wallet wallet;

    @Column(name = "transaction_group_id", nullable = false, updatable = false)
    private UUID transactionGroupId;

    @Enumerated(EnumType.STRING)
    @Column(name = "entry_type", nullable = false, updatable = false, length = 16)
    private LedgerEntryType entryType;

    @Enumerated(EnumType.STRING)
    @Column(name = "operation_type", nullable = false, updatable = false, length = 24)
    private WalletOperationType operationType;

    @Column(name = "amount_paise", nullable = false, updatable = false)
    private long amountPaise;

    @Column(name = "balance_after_paise", nullable = false, updatable = false)
    private long balanceAfterPaise;

    @Column(name = "counterparty_wallet_id", updatable = false)
    private UUID counterpartyWalletId;

    @Column(name = "external_reference", updatable = false, length = 128)
    private String externalReference;

    @Column(updatable = false, length = 255)
    private String description;
}
