package com.SamarthToge.PayCore.repository;

import com.SamarthToge.PayCore.model.Transaction;
import com.SamarthToge.PayCore.model.TransactionType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

    @EntityGraph(attributePaths = "account")
    List<Transaction> findByUserIdOrderByOccurredAtDesc(UUID userId);

    @EntityGraph(attributePaths = "account")
    List<Transaction> findByUserIdAndCategoryNameIgnoreCaseOrderByOccurredAtDesc(UUID userId, String categoryName);

    @EntityGraph(attributePaths = "account")
    List<Transaction> findByUserIdAndTypeOrderByOccurredAtDesc(UUID userId, TransactionType type);

    @EntityGraph(attributePaths = "account")
    List<Transaction> findByUserIdAndOccurredAtBetweenOrderByOccurredAtDesc(
            UUID userId,
            Instant start,
            Instant end
    );

    List<Transaction> findByUserIdAndTypeAndOccurredAtBetween(
            UUID userId,
            TransactionType type,
            Instant start,
            Instant end
    );

    @EntityGraph(attributePaths = "account")
    Optional<Transaction> findByIdAndUserId(UUID id, UUID userId);
}
