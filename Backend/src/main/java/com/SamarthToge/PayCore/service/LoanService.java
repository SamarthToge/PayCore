package com.SamarthToge.PayCore.service;

import com.SamarthToge.PayCore.cache.DashboardCacheStore;
import com.SamarthToge.PayCore.dto.CreateLoanRequest;
import com.SamarthToge.PayCore.dto.LoanResponse;
import com.SamarthToge.PayCore.dto.UpdateLoanRequest;
import com.SamarthToge.PayCore.exception.ResourceNotFoundException;
import com.SamarthToge.PayCore.model.Loan;
import com.SamarthToge.PayCore.model.RecordStatus;
import com.SamarthToge.PayCore.repository.LoanRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Manages peer borrow/lend records and settlement repayments in integer paise.
 */
@Service
@RequiredArgsConstructor
public class LoanService {

    private final LoanRepository loanRepository;
    private final DashboardCacheStore dashboardCacheStore;

    @Transactional
    public LoanResponse createLoan(UUID userId, CreateLoanRequest request) {
        Loan loan = Loan.builder()
                .userId(userId)
                .counterpartyName(request.counterpartyName().trim())
                .direction(request.direction())
                .category(request.category().trim())
                .amountPaise(request.amountPaise())
                .remark(request.remark() == null ? null : request.remark().trim())
                .dueDate(request.dueDate())
                .build();

        LoanResponse saved = LoanResponse.from(loanRepository.save(loan));
        dashboardCacheStore.evictUser(userId);
        return saved;
    }

    @Transactional(readOnly = true)
    public List<LoanResponse> listLoans(UUID userId, String counterpartyName) {
        List<Loan> loans = (counterpartyName != null && !counterpartyName.isBlank())
                ? loanRepository.findByUserIdAndCounterpartyNameContainingIgnoreCase(userId, counterpartyName.trim())
                : loanRepository.findByUserIdOrderByCreatedAtDesc(userId);
        return loans.stream().map(LoanResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public LoanResponse getLoan(UUID userId, UUID loanId) {
        Loan loan = loanRepository.findByIdAndUserId(loanId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found: " + loanId));
        return LoanResponse.from(loan);
    }

    @Transactional
    public LoanResponse updateLoan(UUID userId, UUID loanId, UpdateLoanRequest request) {
        Loan loan = loanRepository.findByIdAndUserId(loanId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found: " + loanId));

        if (request.category() != null && !request.category().isBlank()) {
            loan.setCategory(request.category().trim());
        }
        if (request.remark() != null) {
            loan.setRemark(request.remark().trim());
        }
        if (request.dueDate() != null) {
            loan.setDueDate(request.dueDate());
        }
        if (request.status() != null) {
            loan.setStatus(request.status());
        }
        if (request.paymentPaise() != null) {
            if (loan.getStatus() == RecordStatus.CANCELLED) {
                throw new IllegalStateException("Cannot record payment on a cancelled loan");
            }
            loan.recordPayment(request.paymentPaise());
        }

        LoanResponse updated = LoanResponse.from(loanRepository.save(loan));
        dashboardCacheStore.evictUser(userId);
        return updated;
    }

    @Transactional
    public void deleteLoan(UUID userId, UUID loanId) {
        Loan loan = loanRepository.findByIdAndUserId(loanId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found: " + loanId));
        loanRepository.delete(loan);
        dashboardCacheStore.evictUser(userId);
    }
}
