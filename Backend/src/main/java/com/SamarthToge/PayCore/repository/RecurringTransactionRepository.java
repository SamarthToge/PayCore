package com.SamarthToge.PayCore.repository;

import com.SamarthToge.PayCore.model.RecordStatus;
import com.SamarthToge.PayCore.model.RecurringTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface RecurringTransactionRepository extends JpaRepository<RecurringTransaction, UUID> {

    List<RecurringTransaction> findByUserIdOrderByNextRunDateAsc(UUID userId);

    List<RecurringTransaction> findByStatusAndNextRunDateLessThanEqual(RecordStatus status, LocalDate date);

    Optional<RecurringTransaction> findByIdAndUserId(UUID id, UUID userId);
}
