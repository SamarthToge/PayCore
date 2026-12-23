package com.SamarthToge.PayCore.service;

import com.SamarthToge.PayCore.cache.DashboardCacheStore;
import com.SamarthToge.PayCore.dto.CreateGoalRequest;
import com.SamarthToge.PayCore.dto.GoalResponse;
import com.SamarthToge.PayCore.dto.UpdateGoalRequest;
import com.SamarthToge.PayCore.exception.ResourceNotFoundException;
import com.SamarthToge.PayCore.model.Goal;
import com.SamarthToge.PayCore.model.RecordStatus;
import com.SamarthToge.PayCore.repository.GoalRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Manages savings goals, contributions, and completion state transitions.
 */
@Service
@RequiredArgsConstructor
public class GoalService {

    private final GoalRepository goalRepository;
    private final DashboardCacheStore dashboardCacheStore;

    @Transactional
    public GoalResponse createGoal(UUID userId, CreateGoalRequest request) {
        Goal goal = Goal.builder()
                .userId(userId)
                .title(request.title().trim())
                .category(request.category().trim())
                .targetAmountPaise(request.targetAmountPaise())
                .remark(request.remark() == null ? null : request.remark().trim())
                .targetDate(request.targetDate())
                .build();

        if (request.initialSavedAmountPaise() != null && request.initialSavedAmountPaise() > 0) {
            goal.contribute(request.initialSavedAmountPaise());
        }

        GoalResponse saved = GoalResponse.from(goalRepository.save(goal));
        dashboardCacheStore.evictUser(userId);
        return saved;
    }

    @Transactional(readOnly = true)
    public List<GoalResponse> listGoals(UUID userId, RecordStatus status) {
        List<Goal> goals = status != null
                ? goalRepository.findByUserIdAndStatus(userId, status)
                : goalRepository.findByUserIdOrderByCreatedAtDesc(userId);
        return goals.stream().map(GoalResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public GoalResponse getGoal(UUID userId, UUID goalId) {
        Goal goal = goalRepository.findByIdAndUserId(goalId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Goal not found: " + goalId));
        return GoalResponse.from(goal);
    }

    @Transactional
    public GoalResponse updateGoal(UUID userId, UUID goalId, UpdateGoalRequest request) {
        Goal goal = goalRepository.findByIdAndUserId(goalId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Goal not found: " + goalId));

        if (request.title() != null && !request.title().isBlank()) {
            goal.setTitle(request.title().trim());
        }
        if (request.category() != null && !request.category().isBlank()) {
            goal.setCategory(request.category().trim());
        }
        if (request.targetAmountPaise() != null) {
            goal.setTargetAmountPaise(request.targetAmountPaise());
            if (goal.getSavedAmountPaise() >= goal.getTargetAmountPaise()
                    && goal.getStatus() == RecordStatus.ACTIVE) {
                goal.setStatus(RecordStatus.COMPLETED);
            }
        }
        if (request.remark() != null) {
            goal.setRemark(request.remark().trim());
        }
        if (request.targetDate() != null) {
            goal.setTargetDate(request.targetDate());
        }
        if (request.status() != null) {
            goal.setStatus(request.status());
        }
        if (request.contributionPaise() != null) {
            goal.contribute(request.contributionPaise());
        }

        GoalResponse updated = GoalResponse.from(goalRepository.save(goal));
        dashboardCacheStore.evictUser(userId);
        return updated;
    }

    @Transactional
    public void deleteGoal(UUID userId, UUID goalId) {
        Goal goal = goalRepository.findByIdAndUserId(goalId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Goal not found: " + goalId));
        goalRepository.delete(goal);
        dashboardCacheStore.evictUser(userId);
    }
}
