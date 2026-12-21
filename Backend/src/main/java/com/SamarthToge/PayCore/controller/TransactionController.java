package com.SamarthToge.PayCore.controller;

import com.SamarthToge.PayCore.dto.CreateTransactionRequest;
import com.SamarthToge.PayCore.dto.TransactionResponse;
import com.SamarthToge.PayCore.dto.UpdateTransactionRequest;
import com.SamarthToge.PayCore.model.TransactionType;
import com.SamarthToge.PayCore.security.CurrentUserProvider;
import com.SamarthToge.PayCore.service.TransactionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/transactions")
@RequiredArgsConstructor
@Tag(name = "Transactions", description = "Income, expense, and transfer ledger operations")
public class TransactionController {

    private final TransactionService transactionService;
    private final CurrentUserProvider currentUserProvider;

    @PostMapping
    @Operation(summary = "Record a new transaction")
    public ResponseEntity<TransactionResponse> create(@Valid @RequestBody CreateTransactionRequest request) {
        UUID userId = currentUserProvider.getCurrentUserId();
        TransactionResponse created = transactionService.createTransaction(userId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "List user transactions with optional category and type filters")
    public ResponseEntity<List<TransactionResponse>> list(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) TransactionType type
    ) {
        UUID userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.ok(transactionService.listTransactions(userId, category, type));
    }

    @GetMapping("/category/{category}")
    @Operation(summary = "List user transactions filtered by category name")
    public ResponseEntity<List<TransactionResponse>> listByCategory(@PathVariable String category) {
        UUID userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.ok(transactionService.listTransactions(userId, category, null));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get transaction by ID")
    public ResponseEntity<TransactionResponse> getById(@PathVariable UUID id) {
        UUID userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.ok(transactionService.getTransaction(userId, id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a transaction and recalculate account balance")
    public ResponseEntity<TransactionResponse> update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateTransactionRequest request
    ) {
        UUID userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.ok(transactionService.updateTransaction(userId, id, request));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a transaction and reverse its balance impact")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        UUID userId = currentUserProvider.getCurrentUserId();
        transactionService.deleteTransaction(userId, id);
        return ResponseEntity.noContent().build();
    }
}
