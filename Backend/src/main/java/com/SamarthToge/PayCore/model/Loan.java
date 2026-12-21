package com.SamarthToge.PayCore.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Peer borrow/lend tracking record storing principal and settled amounts in integer paise.
 */
@Entity
@Table(
        name = "loans",
        indexes = @Index(name = "idx_loans_user_counterparty", columnList = "user_id, counterparty_name")
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Loan extends BaseAuditEntity {

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(name = "counterparty_name", nullable = false, length = 120)
    private String counterpartyName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private LoanDirection direction;

    @Column(nullable = false, length = 80)
    private String category;

    @Column(name = "amount_paise", nullable = false)
    private long amountPaise;

    @Column(name = "settled_amount_paise", nullable = false)
    @Builder.Default
    private long settledAmountPaise = 0L;

    @Column(length = 255)
    private String remark;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private RecordStatus status = RecordStatus.ACTIVE;

    @Column(name = "due_date")
    private LocalDate dueDate;

    /** Records a repayment/settlement and marks the loan SETTLED when fully repaid. */
    public void recordPayment(long paymentPaise) {
        if (paymentPaise <= 0) {
            throw new IllegalArgumentException("Loan payment must be positive");
        }
        long remaining = amountPaise - settledAmountPaise;
        if (paymentPaise > remaining) {
            throw new IllegalArgumentException("Payment exceeds remaining loan balance");
        }
        this.settledAmountPaise += paymentPaise;
        if (this.settledAmountPaise == this.amountPaise) {
            this.status = RecordStatus.SETTLED;
        }
    }
}
