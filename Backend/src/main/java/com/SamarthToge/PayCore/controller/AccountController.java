package com.SamarthToge.PayCore.controller;

import com.SamarthToge.PayCore.dto.AccountResponse;
import com.SamarthToge.PayCore.dto.CreateAccountRequest;
import com.SamarthToge.PayCore.security.CurrentUserProvider;
import com.SamarthToge.PayCore.service.AccountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/accounts")
@RequiredArgsConstructor
@Tag(name = "Accounts", description = "Personal finance accounts with integer-paise balances")
public class AccountController {

    private final AccountService accountService;
    private final CurrentUserProvider currentUserProvider;

    @PostMapping
    @Operation(summary = "Create a financial account")
    public ResponseEntity<AccountResponse> create(@Valid @RequestBody CreateAccountRequest request) {
        UUID userId = currentUserProvider.getCurrentUserId();
        AccountResponse created = accountService.createAccount(userId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "List accounts for authenticated user")
    public ResponseEntity<List<AccountResponse>> list() {
        return ResponseEntity.ok(accountService.getAccounts(currentUserProvider.getCurrentUserId()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get account by ID")
    public ResponseEntity<AccountResponse> getById(@PathVariable UUID id) {
        return ResponseEntity.ok(accountService.getAccount(currentUserProvider.getCurrentUserId(), id));
    }
}
