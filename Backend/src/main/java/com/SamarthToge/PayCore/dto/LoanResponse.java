package com.SamarthToge.PayCore.dto;

import com.SamarthToge.PayCore.model.Loan;
import com.SamarthToge.PayCore.model.LoanDirection;
import com.SamarthToge.PayCore.model.RecordStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Response representation of a peer loan record with remaining balance in paise.
 */
public record LoanResponse(
        UUID id,
        String counterpartyName,
        LoanDirection direction,
        String category,
        long amountPaise,
        long settledAmountPaise,
        long remainingAmountPaise,
        String remark,
        RecordStatus status,
        LocalDate dueDate,
        Instant createdAt,
        Instant updatedAt
) {
    public static LoanResponse from(Loan loan) {
        long remaining = Math.max(0L, loan.getAmountPaise() - loan.getSettledAmountPaise());
        return new LoanResponse(
                loan.getId(),
                loan.getCounterpartyName(),
                loan.getDirection(),
                loan.getCategory(),
                loan.getAmountPaise(),
                loan.getSettledAmountPaise(),
                remaining,
                loan.getRemark(),
                loan.getStatus(),
                loan.getDueDate(),
                loan.getCreatedAt(),
                loan.getUpdatedAt()
        );
    }
}
