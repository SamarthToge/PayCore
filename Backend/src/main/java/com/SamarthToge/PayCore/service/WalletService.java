package com.SamarthToge.PayCore.service;

import com.SamarthToge.PayCore.dto.CreateTopUpOrderRequest;
import com.SamarthToge.PayCore.dto.TopUpOrderResponse;
import com.SamarthToge.PayCore.dto.VerifyTopUpRequest;
import com.SamarthToge.PayCore.dto.WalletLedgerEntryResponse;
import com.SamarthToge.PayCore.dto.WalletReconciliationItem;
import com.SamarthToge.PayCore.dto.WalletReconciliationResponse;
import com.SamarthToge.PayCore.dto.WalletResponse;
import com.SamarthToge.PayCore.dto.WalletTransferRequest;
import com.SamarthToge.PayCore.dto.WalletTransferResponse;
import com.SamarthToge.PayCore.exception.ResourceNotFoundException;
import com.SamarthToge.PayCore.model.LedgerEntryType;
import com.SamarthToge.PayCore.model.TopUpOrderStatus;
import com.SamarthToge.PayCore.model.Wallet;
import com.SamarthToge.PayCore.model.WalletLedgerEntry;
import com.SamarthToge.PayCore.model.WalletOperationType;
import com.SamarthToge.PayCore.model.WalletStatus;
import com.SamarthToge.PayCore.model.WalletTopUpOrder;
import com.SamarthToge.PayCore.observability.Audited;
import com.SamarthToge.PayCore.repository.WalletLedgerEntryRepository;
import com.SamarthToge.PayCore.repository.WalletRepository;
import com.SamarthToge.PayCore.repository.WalletTopUpOrderRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Closed-loop wallet engine enforcing double-entry ledger writes, idempotency,
 * Razorpay test-mode verification, and deadlock-free ordered pessimistic locking.
 */
@Service
@RequiredArgsConstructor
public class WalletService {

    private static final String OP_WALLET_TOPUP = "WALLET_TOPUP";
    private static final String OP_WALLET_TRANSFER = "WALLET_TRANSFER";
    private static final String DEFAULT_CURRENCY = "INR";

    private final WalletRepository walletRepository;
    private final WalletLedgerEntryRepository ledgerEntryRepository;
    private final WalletTopUpOrderRepository topUpOrderRepository;
    private final RazorpaySignatureVerifier signatureVerifier;
    private final IdempotencyCoordinator idempotencyCoordinator;
    private final TransactionTemplate transactionTemplate;

    @Transactional
    public WalletResponse createWallet(UUID userId) {
        if (walletRepository.existsByUserId(userId)) {
            throw new IllegalStateException("Wallet already exists for authenticated user");
        }

        String walletNumber = "PC-" + UUID.randomUUID().toString()
                .replace("-", "")
                .substring(0, 12)
                .toUpperCase(Locale.ROOT);

        Wallet wallet = Wallet.builder()
                .userId(userId)
                .walletNumber(walletNumber)
                .balancePaise(0L)
                .currency(DEFAULT_CURRENCY)
                .status(WalletStatus.ACTIVE)
                .build();

        return WalletResponse.from(walletRepository.save(wallet));
    }

    @Transactional(readOnly = true)
    public WalletResponse getMyWallet(UUID userId) {
        Wallet wallet = walletRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet not found for user: " + userId));
        return WalletResponse.from(wallet);
    }

    @Transactional(readOnly = true)
    public List<WalletLedgerEntryResponse> getLedger(UUID userId) {
        Wallet wallet = walletRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet not found for user: " + userId));
        return ledgerEntryRepository.findByWallet_IdOrderByCreatedAtDescIdDesc(wallet.getId()).stream()
                .map(WalletLedgerEntryResponse::from)
                .toList();
    }

    @Transactional
    public TopUpOrderResponse createTopUpOrder(UUID userId, CreateTopUpOrderRequest request) {
        String currency = (request.currency() == null || request.currency().isBlank())
                ? DEFAULT_CURRENCY
                : request.currency().trim().toUpperCase(Locale.ROOT);
        if (!DEFAULT_CURRENCY.equals(currency)) {
            throw new IllegalArgumentException("Only INR currency is supported for closed-loop wallets");
        }

        Wallet wallet = walletRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Wallet not found for user: " + userId));
        if (wallet.getStatus() != WalletStatus.ACTIVE) {
            throw new IllegalStateException("Cannot top up a non-active wallet: " + wallet.getStatus());
        }

        String razorpayOrderId = "order_" + UUID.randomUUID().toString()
                .replace("-", "")
                .substring(0, 16);

        WalletTopUpOrder order = WalletTopUpOrder.builder()
                .userId(userId)
                .walletId(wallet.getId())
                .razorpayOrderId(razorpayOrderId)
                .amountPaise(request.amountPaise())
                .currency(currency)
                .status(TopUpOrderStatus.CREATED)
                .build();

        WalletTopUpOrder saved = topUpOrderRepository.save(order);
        return TopUpOrderResponse.from(saved, signatureVerifier.getKeyId(), signatureVerifier.isTestMode());
    }

    @Audited(action = "WALLET_TOPUP_VERIFY")
    public WalletLedgerEntryResponse verifyAndCreditTopUp(
            UUID userId,
            String idempotencyKey,
            VerifyTopUpRequest request
    ) {
        signatureVerifier.verifySignature(
                request.razorpayOrderId(),
                request.razorpayPaymentId(),
                request.razorpaySignature()
        );

        if (idempotencyKey != null && !idempotencyKey.isBlank()) {
            return idempotencyCoordinator.run(
                    userId,
                    OP_WALLET_TOPUP,
                    idempotencyKey,
                    request,
                    WalletLedgerEntryResponse.class,
                    () -> settleVerifiedTopUp(userId, request)
            );
        }
        return transactionTemplate.execute(status -> settleVerifiedTopUp(userId, request));
    }

    @Audited(action = "WALLET_P2P_TRANSFER")
    public WalletTransferResponse transfer(
            UUID senderUserId,
            String idempotencyKey,
            WalletTransferRequest request
    ) {
        if (senderUserId.equals(request.recipientUserId())) {
            throw new IllegalArgumentException("Sender and recipient wallets must belong to different users");
        }

        return idempotencyCoordinator.run(
                senderUserId,
                OP_WALLET_TRANSFER,
                idempotencyKey,
                request,
                WalletTransferResponse.class,
                () -> executeLockedTransfer(senderUserId, request)
        );
    }

    @Audited(action = "WALLET_RECONCILE")
    @Transactional(readOnly = true)
    public WalletReconciliationResponse reconcileAll() {
        List<Wallet> wallets = walletRepository.findAll();
        List<WalletReconciliationItem> items = new ArrayList<>(wallets.size());
        int mismatched = 0;

        for (Wallet wallet : wallets) {
            long credits = ledgerEntryRepository.sumAmountByWalletIdAndEntryType(
                    wallet.getId(), LedgerEntryType.CREDIT);
            long debits = ledgerEntryRepository.sumAmountByWalletIdAndEntryType(
                    wallet.getId(), LedgerEntryType.DEBIT);
            long net = credits - debits;
            boolean matched = wallet.getBalancePaise() == net && wallet.getBalancePaise() >= 0L;
            if (!matched) {
                mismatched++;
            }
            items.add(new WalletReconciliationItem(
                    wallet.getId(),
                    wallet.getUserId(),
                    wallet.getWalletNumber(),
                    wallet.getBalancePaise(),
                    credits,
                    debits,
                    net,
                    matched
            ));
        }

        long totalBalances = walletRepository.sumAllBalancesPaise();
        long totalTopUpCredits = ledgerEntryRepository.sumAmountByOperationTypeAndEntryType(
                WalletOperationType.TOPUP, LedgerEntryType.CREDIT);
        long totalP2PDebits = ledgerEntryRepository.sumAmountByOperationTypeAndEntryType(
                WalletOperationType.P2P_TRANSFER, LedgerEntryType.DEBIT);
        long totalP2PCredits = ledgerEntryRepository.sumAmountByOperationTypeAndEntryType(
                WalletOperationType.P2P_TRANSFER, LedgerEntryType.CREDIT);

        long closedLoopDrift = totalBalances - totalTopUpCredits;
        long p2pImbalance = totalP2PCredits - totalP2PDebits;
        boolean balanced = mismatched == 0 && closedLoopDrift == 0L && p2pImbalance == 0L;

        return new WalletReconciliationResponse(
                balanced,
                totalBalances,
                totalTopUpCredits,
                totalP2PDebits,
                totalP2PCredits,
                closedLoopDrift,
                p2pImbalance,
                wallets.size(),
                mismatched,
                items,
                Instant.now()
        );
    }

    private WalletLedgerEntryResponse settleVerifiedTopUp(UUID userId, VerifyTopUpRequest request) {
        WalletTopUpOrder order = topUpOrderRepository
                .findByRazorpayOrderIdAndUserIdForUpdate(request.razorpayOrderId().trim(), userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Top-up order not found: " + request.razorpayOrderId()));

        if (order.getStatus() == TopUpOrderStatus.PAID) {
            throw new IllegalStateException("Top-up order has already been credited: " + order.getRazorpayOrderId());
        }

        Wallet wallet = walletRepository.findByIdForUpdate(order.getWalletId())
                .orElseThrow(() -> new ResourceNotFoundException("Wallet not found: " + order.getWalletId()));

        wallet.credit(order.getAmountPaise());
        walletRepository.save(wallet);

        String paymentId = request.razorpayPaymentId().trim();
        order.setStatus(TopUpOrderStatus.PAID);
        order.setRazorpayPaymentId(paymentId);
        topUpOrderRepository.save(order);

        WalletLedgerEntry entry = WalletLedgerEntry.builder()
                .wallet(wallet)
                .transactionGroupId(UUID.randomUUID())
                .entryType(LedgerEntryType.CREDIT)
                .operationType(WalletOperationType.TOPUP)
                .amountPaise(order.getAmountPaise())
                .balanceAfterPaise(wallet.getBalancePaise())
                .externalReference(paymentId)
                .description("Razorpay test-mode top-up (" + order.getRazorpayOrderId() + ")")
                .build();

        return WalletLedgerEntryResponse.from(ledgerEntryRepository.save(entry));
    }

    private WalletTransferResponse executeLockedTransfer(UUID senderUserId, WalletTransferRequest request) {
        UUID recipientUserId = request.recipientUserId();

        // Enforce strict global UUID lock ordering to eliminate A->B / B->A lock inversion deadlocks.
        UUID firstUserId = senderUserId.compareTo(recipientUserId) < 0 ? senderUserId : recipientUserId;
        UUID secondUserId = senderUserId.compareTo(recipientUserId) < 0 ? recipientUserId : senderUserId;

        Wallet firstWallet = walletRepository.findByUserIdForUpdate(firstUserId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        firstUserId.equals(senderUserId)
                                ? "Sender wallet not found for user: " + firstUserId
                                : "Recipient wallet not found for user: " + firstUserId));
        Wallet secondWallet = walletRepository.findByUserIdForUpdate(secondUserId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        secondUserId.equals(senderUserId)
                                ? "Sender wallet not found for user: " + secondUserId
                                : "Recipient wallet not found for user: " + secondUserId));

        Wallet senderWallet = senderUserId.equals(firstUserId) ? firstWallet : secondWallet;
        Wallet recipientWallet = senderUserId.equals(firstUserId) ? secondWallet : firstWallet;

        senderWallet.debit(request.amountPaise());
        recipientWallet.credit(request.amountPaise());

        walletRepository.save(senderWallet);
        walletRepository.save(recipientWallet);

        UUID groupId = UUID.randomUUID();
        String note = (request.description() == null || request.description().isBlank())
                ? "Internal P2P wallet transfer"
                : request.description().trim();

        WalletLedgerEntry debitEntry = WalletLedgerEntry.builder()
                .wallet(senderWallet)
                .transactionGroupId(groupId)
                .entryType(LedgerEntryType.DEBIT)
                .operationType(WalletOperationType.P2P_TRANSFER)
                .amountPaise(request.amountPaise())
                .balanceAfterPaise(senderWallet.getBalancePaise())
                .counterpartyWalletId(recipientWallet.getId())
                .description(note)
                .build();

        WalletLedgerEntry creditEntry = WalletLedgerEntry.builder()
                .wallet(recipientWallet)
                .transactionGroupId(groupId)
                .entryType(LedgerEntryType.CREDIT)
                .operationType(WalletOperationType.P2P_TRANSFER)
                .amountPaise(request.amountPaise())
                .balanceAfterPaise(recipientWallet.getBalancePaise())
                .counterpartyWalletId(senderWallet.getId())
                .description(note)
                .build();

        ledgerEntryRepository.saveAll(List.of(debitEntry, creditEntry));

        return new WalletTransferResponse(
                groupId,
                senderWallet.getId(),
                recipientWallet.getId(),
                request.amountPaise(),
                senderWallet.getBalancePaise(),
                note,
                Instant.now()
        );
    }
}
