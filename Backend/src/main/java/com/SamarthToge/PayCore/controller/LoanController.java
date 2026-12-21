package com.SamarthToge.PayCore.controller;

import com.SamarthToge.PayCore.dto.CreateLoanRequest;
import com.SamarthToge.PayCore.dto.LoanResponse;
import com.SamarthToge.PayCore.dto.UpdateLoanRequest;
import com.SamarthToge.PayCore.security.CurrentUserProvider;
import com.SamarthToge.PayCore.service.LoanService;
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
@RequestMapping("/api/v1/loans")
@RequiredArgsConstructor
@Tag(name = "Loans", description = "Peer borrow/lend tracking and settlements")
public class LoanController {

    private final LoanService loanService;
    private final CurrentUserProvider currentUserProvider;

    @PostMapping
    @Operation(summary = "Create a peer borrow or lend record")
    public ResponseEntity<LoanResponse> create(@Valid @RequestBody CreateLoanRequest request) {
        UUID userId = currentUserProvider.getCurrentUserId();
        LoanResponse created = loanService.createLoan(userId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "List peer loans with optional counterparty name filter")
    public ResponseEntity<List<LoanResponse>> list(@RequestParam(required = false) String name) {
        return ResponseEntity.ok(loanService.listLoans(currentUserProvider.getCurrentUserId(), name));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get peer loan by ID")
    public ResponseEntity<LoanResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(loanService.getLoan(currentUserProvider.getCurrentUserId(), id));
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Record a repayment or update loan metadata")
    public ResponseEntity<LoanResponse> update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateLoanRequest request
    ) {
        return ResponseEntity.ok(loanService.updateLoan(currentUserProvider.getCurrentUserId(), id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a peer loan record")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        loanService.deleteLoan(currentUserProvider.getCurrentUserId(), id);
        return ResponseEntity.noContent().build();
    }
}
