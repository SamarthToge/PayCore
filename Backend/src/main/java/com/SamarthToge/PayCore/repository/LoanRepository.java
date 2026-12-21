package com.SamarthToge.PayCore.repository;

import com.SamarthToge.PayCore.model.Loan;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LoanRepository extends JpaRepository<Loan, UUID> {

    List<Loan> findByUserIdOrderByCreatedAtDesc(UUID userId);

    List<Loan> findByUserIdAndCounterpartyNameContainingIgnoreCase(UUID userId, String counterpartyName);

    Optional<Loan> findByIdAndUserId(UUID id, UUID userId);
}
