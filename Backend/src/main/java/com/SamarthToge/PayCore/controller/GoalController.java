package com.SamarthToge.PayCore.controller;

import com.SamarthToge.PayCore.dto.CreateGoalRequest;
import com.SamarthToge.PayCore.dto.GoalResponse;
import com.SamarthToge.PayCore.dto.UpdateGoalRequest;
import com.SamarthToge.PayCore.model.RecordStatus;
import com.SamarthToge.PayCore.security.CurrentUserProvider;
import com.SamarthToge.PayCore.service.GoalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/goals")
@RequiredArgsConstructor
@Tag(name = "Goals", description = "Savings goals and contribution tracking")
public class GoalController {

    private final GoalService goalService;
    private final CurrentUserProvider currentUserProvider;

    @PostMapping
    @Operation(summary = "Create a savings goal")
    public ResponseEntity<GoalResponse> create(@Valid @RequestBody CreateGoalRequest request) {
        UUID userId = currentUserProvider.getCurrentUserId();
        GoalResponse created = goalService.createGoal(userId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "List user savings goals")
    public ResponseEntity<List<GoalResponse>> list(@RequestParam(required = false) RecordStatus status) {
        return ResponseEntity.ok(goalService.listGoals(currentUserProvider.getCurrentUserId(), status));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get savings goal by ID")
    public ResponseEntity<GoalResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(goalService.getGoal(currentUserProvider.getCurrentUserId(), id));
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Contribute to or update a savings goal")
    public ResponseEntity<GoalResponse> update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateGoalRequest request
    ) {
        return ResponseEntity.ok(goalService.updateGoal(currentUserProvider.getCurrentUserId(), id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a savings goal")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        goalService.deleteGoal(currentUserProvider.getCurrentUserId(), id);
        return ResponseEntity.noContent().build();
    }
}
