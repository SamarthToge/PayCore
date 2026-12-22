package com.SamarthToge.PayCore.model;

import com.SamarthToge.PayCore.exception.InsufficientBalanceException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/**
 * Closed-loop user wallet storing balance strictly in non-negative integer paise.
 */
@Entity
@Table(
        name = "wallets",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_wallets_user_id", columnNames = "user_id"),
                @UniqueConstraint(name = "uk_wallets_wallet_number", columnNames = "wallet_number")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Wallet extends BaseAuditEntity {

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "wallet_number", nullable = false, updatable = false, length = 32)
    private String walletNumber;

    @Column(name = "balance_paise", nullable = false)
    @Builder.Default
    private long balancePaise = 0L;

    @Column(nullable = false, length = 3)
    @Builder.Default
    private String currency = "INR";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private WalletStatus status = WalletStatus.ACTIVE;

    @Version
    @Column(nullable = false)
    private long version;

    /** Credits a strictly positive amount in paise to an active wallet. */
    public void credit(long amountPaise) {
        ensureActive();
        if (amountPaise <= 0) {
            throw new IllegalArgumentException("Wallet credit amount must be strictly positive");
        }
        this.balancePaise = Math.addExact(this.balancePaise, amountPaise);
    }

    /** Debits a strictly positive amount in paise from an active wallet, rejecting overdrafts. */
    public void debit(long amountPaise) {
        ensureActive();
        if (amountPaise <= 0) {
            throw new IllegalArgumentException("Wallet debit amount must be strictly positive");
        }
        if (this.balancePaise < amountPaise) {
            throw new InsufficientBalanceException("Insufficient wallet balance");
        }
        this.balancePaise -= amountPaise;
    }

    private void ensureActive() {
        if (this.status != WalletStatus.ACTIVE) {
            throw new IllegalStateException("Wallet is not active: " + this.status);
        }
    }
}
