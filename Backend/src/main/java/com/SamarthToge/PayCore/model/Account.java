package com.SamarthToge.PayCore.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.UUID;

/**
 * User-owned financial account (cash, bank, UPI) storing balance strictly in integer paise.
 */
@Entity
@Table(
        name = "accounts",
        indexes = @Index(name = "idx_accounts_user_id", columnList = "user_id")
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Account extends BaseAuditEntity {

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(name = "account_type", nullable = false, length = 40)
    @Builder.Default
    private String accountType = "BANK";

    @Column(name = "balance_paise", nullable = false)
    @Builder.Default
    private long balancePaise = 0L;

    /** Credits a strictly positive amount in paise to this account. */
    public void credit(long amountPaise) {
        if (amountPaise <= 0) {
            throw new IllegalArgumentException("Credit amount must be positive");
        }
        this.balancePaise += amountPaise;
    }

    /** Debits a strictly positive amount in paise, rejecting overdrafts. */
    public void debit(long amountPaise) {
        if (amountPaise <= 0) {
            throw new IllegalArgumentException("Debit amount must be positive");
        }
        if (this.balancePaise < amountPaise) {
            throw new IllegalStateException("Insufficient account balance");
        }
        this.balancePaise -= amountPaise;
    }
}
