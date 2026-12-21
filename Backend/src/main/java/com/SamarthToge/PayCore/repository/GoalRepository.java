package com.SamarthToge.PayCore.repository;

import com.SamarthToge.PayCore.model.Goal;
import com.SamarthToge.PayCore.model.RecordStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface GoalRepository extends JpaRepository<Goal, UUID> {

    List<Goal> findByUserIdOrderByCreatedAtDesc(UUID userId);

    List<Goal> findByUserIdAndStatus(UUID userId, RecordStatus status);

    Optional<Goal> findByIdAndUserId(UUID id, UUID userId);
}
