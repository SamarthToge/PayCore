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
 * User savings target tracking progress in integer paise toward a target date.
 */
@Entity
@Table(
        name = "goals",
        indexes = @Index(name = "idx_goals_user_status", columnList = "user_id, status")
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Goal extends BaseAuditEntity {

    @Column(name = "user_id", nullable = false)
    private UUID userId;

    @Column(nullable = false, length = 120)
    private String title;

    @Column(nullable = false, length = 80)
    private String category;

    @Column(name = "target_amount_paise", nullable = false)
    private long targetAmountPaise;

    @Column(name = "saved_amount_paise", nullable = false)
    @Builder.Default
    private long savedAmountPaise = 0L;

    @Column(length = 255)
    private String remark;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    @Builder.Default
    private RecordStatus status = RecordStatus.ACTIVE;

    @Column(name = "target_date")
    private LocalDate targetDate;

    /** Allocates funds toward this savings goal and transitions to COMPLETED when reached. */
    public void contribute(long amountPaise) {
        if (amountPaise <= 0) {
            throw new IllegalArgumentException("Goal contribution must be positive");
        }
        if (status == RecordStatus.CANCELLED) {
            throw new IllegalStateException("Cannot contribute to a cancelled goal");
        }
        this.savedAmountPaise += amountPaise;
        if (this.savedAmountPaise >= this.targetAmountPaise) {
            this.status = RecordStatus.COMPLETED;
        }
    }
}
