package com.SamarthToge.PayCore.controller;

import com.SamarthToge.PayCore.dto.CreateTopUpOrderRequest;
import com.SamarthToge.PayCore.dto.TopUpOrderResponse;
import com.SamarthToge.PayCore.dto.VerifyTopUpRequest;
import com.SamarthToge.PayCore.dto.WalletLedgerEntryResponse;
import com.SamarthToge.PayCore.dto.WalletReconciliationResponse;
import com.SamarthToge.PayCore.dto.WalletResponse;
import com.SamarthToge.PayCore.dto.WalletTransferRequest;
import com.SamarthToge.PayCore.dto.WalletTransferResponse;
import com.SamarthToge.PayCore.security.CurrentUserProvider;
import com.SamarthToge.PayCore.service.WalletService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/wallets")
@RequiredArgsConstructor
@Tag(name = "Wallets", description = "Phase 2 closed-loop wallet, Razorpay test-mode top-up, and P2P transfers")
public class WalletController {

    private final WalletService walletService;
    private final CurrentUserProvider currentUserProvider;

    @PostMapping
    @Operation(summary = "Provision a closed-loop INR wallet for the authenticated user")
    public ResponseEntity<WalletResponse> createWallet() {
        UUID userId = currentUserProvider.getCurrentUserId();
        WalletResponse created = walletService.createWallet(userId);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/me")
                .build()
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/me")
    @Operation(summary = "Get the authenticated user's wallet details")
    public ResponseEntity<WalletResponse> getMyWallet() {
        return ResponseEntity.ok(walletService.getMyWallet(currentUserProvider.getCurrentUserId()));
    }

    @GetMapping("/me/ledger")
    @Operation(summary = "Get immutable double-entry ledger history for the authenticated user's wallet")
    public ResponseEntity<List<WalletLedgerEntryResponse>> getMyLedger() {
        return ResponseEntity.ok(walletService.getLedger(currentUserProvider.getCurrentUserId()));
    }

    @PostMapping("/me/topups/order")
    @Operation(summary = "Create a Razorpay test-mode wallet top-up order")
    public ResponseEntity<TopUpOrderResponse> createTopUpOrder(
            @Valid @RequestBody CreateTopUpOrderRequest request
    ) {
        UUID userId = currentUserProvider.getCurrentUserId();
        TopUpOrderResponse order = walletService.createTopUpOrder(userId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{orderId}")
                .buildAndExpand(order.razorpayOrderId())
                .toUri();
        return ResponseEntity.created(location).body(order);
    }

    @PostMapping("/me/topups/verify")
    @Operation(summary = "Verify Razorpay test-mode signature and atomically credit wallet")
    public ResponseEntity<WalletLedgerEntryResponse> verifyTopUp(
            @Parameter(description = "Optional idempotency key for safe retry replay")
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody VerifyTopUpRequest request
    ) {
        UUID userId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.ok(walletService.verifyAndCreditTopUp(userId, idempotencyKey, request));
    }

    @PostMapping("/transfers")
    @Operation(summary = "Execute an idempotent, deadlock-free atomic P2P wallet transfer")
    public ResponseEntity<WalletTransferResponse> transfer(
            @Parameter(description = "Required client-generated idempotency key", required = true)
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody WalletTransferRequest request
    ) {
        UUID senderUserId = currentUserProvider.getCurrentUserId();
        return ResponseEntity.ok(walletService.transfer(senderUserId, idempotencyKey, request));
    }

    @GetMapping("/reconcile")
    @PreAuthorize("hasAnyAuthority('ADMIN', 'ROLE_ADMIN')")
    @Operation(summary = "Admin reconciliation verifying closed-loop balances against double-entry ledger")
    public ResponseEntity<WalletReconciliationResponse> reconcile() {
        return ResponseEntity.ok(walletService.reconcileAll());
    }
}
