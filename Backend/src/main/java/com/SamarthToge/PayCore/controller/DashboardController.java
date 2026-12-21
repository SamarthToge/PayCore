package com.SamarthToge.PayCore.controller;

import com.SamarthToge.PayCore.dto.DashboardSummaryResponse;
import com.SamarthToge.PayCore.security.CurrentUserProvider;
import com.SamarthToge.PayCore.service.DashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;

@RestController
@RequestMapping("/api/v1/dashboard")
@RequiredArgsConstructor
@Tag(name = "Dashboard", description = "Aggregated personal finance summary and category breakdowns")
public class DashboardController {

    private final DashboardService dashboardService;
    private final CurrentUserProvider currentUserProvider;

    @GetMapping("/summary")
    @Operation(summary = "Get monthly cashflow, account balances, goals, and loans summary")
    public ResponseEntity<DashboardSummaryResponse> getSummary(
            @Parameter(description = "Target month in YYYY-MM format (defaults to current UTC month)", example = "2026-12")
            @RequestParam(required = false)
            @DateTimeFormat(pattern = "yyyy-MM")
            YearMonth month
    ) {
        return ResponseEntity.ok(dashboardService.getSummary(currentUserProvider.getCurrentUserId(), month));
    }
}
