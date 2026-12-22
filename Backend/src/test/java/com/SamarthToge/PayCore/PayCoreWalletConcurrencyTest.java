package com.SamarthToge.PayCore;

import com.SamarthToge.PayCore.dto.CreateTopUpOrderRequest;
import com.SamarthToge.PayCore.dto.TopUpOrderResponse;
import com.SamarthToge.PayCore.dto.VerifyTopUpRequest;
import com.SamarthToge.PayCore.dto.WalletReconciliationResponse;
import com.SamarthToge.PayCore.dto.WalletResponse;
import com.SamarthToge.PayCore.dto.WalletTransferRequest;
import com.SamarthToge.PayCore.dto.WalletTransferResponse;
import com.SamarthToge.PayCore.exception.InsufficientBalanceException;
import com.SamarthToge.PayCore.model.WalletLedgerEntry;
import com.SamarthToge.PayCore.repository.WalletLedgerEntryRepository;
import com.SamarthToge.PayCore.service.WalletService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
class PayCoreWalletConcurrencyTest {

    private static final String EPHEMERAL_RAZORPAY_SECRET = generateEphemeralSecret();
    private static final String EPHEMERAL_JWT_SECRET = generateEphemeralSecret();

    @Autowired
    private WalletService walletService;

    @Autowired
    private WalletLedgerEntryRepository ledgerEntryRepository;

    @DynamicPropertySource
    static void registerSecrets(DynamicPropertyRegistry registry) {
        registry.add("security.jwt.secret", () -> EPHEMERAL_JWT_SECRET);
        registry.add("razorpay.key-id", () -> "rzp_test_concurrency");
        registry.add("razorpay.key-secret", () -> EPHEMERAL_RAZORPAY_SECRET);
        registry.add("razorpay.test-mode", () -> "true");
    }

    @Test
    void bidirectionalConcurrentTransfersPreventDeadlocksAndPreserveExactTotalBalance() throws Exception {
        UUID userA = UUID.randomUUID();
        UUID userB = UUID.randomUUID();
        seedWalletWithBalance(userA, 100_000L);
        seedWalletWithBalance(userB, 100_000L);

        int threads = 16;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<WalletTransferResponse>> tasks = new ArrayList<>(threads);

        for (int i = 0; i < threads; i++) {
            final int idx = i;
            tasks.add(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                UUID sender = (idx % 2 == 0) ? userA : userB;
                UUID recipient = (idx % 2 == 0) ? userB : userA;
                return walletService.transfer(
                        sender,
                        "bidir-" + idx + "-" + UUID.randomUUID(),
                        new WalletTransferRequest(recipient, 5_000L, "Bidirectional stress #" + idx)
                );
            });
        }

        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Future<WalletTransferResponse>> futures = tasks.stream().map(pool::submit).toList();
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            for (Future<WalletTransferResponse> future : futures) {
                future.get(15, TimeUnit.SECONDS);
            }
        }

        WalletResponse walletA = walletService.getMyWallet(userA);
        WalletResponse walletB = walletService.getMyWallet(userB);
        assertEquals(200_000L, walletA.balancePaise() + walletB.balancePaise());
        assertEquals(100_000L, walletA.balancePaise());
        assertEquals(100_000L, walletB.balancePaise());

        WalletReconciliationResponse report = walletService.reconcileAll();
        assertTrue(report.balanced());
        assertEquals(0L, report.closedLoopDriftPaise());
        assertEquals(0L, report.p2pImbalancePaise());
        assertEquals(0, report.mismatchedWalletsCount());
    }

    @Test
    void parallelOverdraftAttemptsNeverDriveWalletBalanceNegative() throws Exception {
        UUID sender = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        seedWalletWithBalance(sender, 50_000L);
        seedWalletWithBalance(recipient, 0L);

        int threads = 20;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<Boolean>> tasks = new ArrayList<>(threads);

        for (int i = 0; i < threads; i++) {
            final int idx = i;
            tasks.add(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                try {
                    walletService.transfer(
                            sender,
                            "race-overdraft-" + idx + "-" + UUID.randomUUID(),
                            new WalletTransferRequest(recipient, 15_000L, "Race debit #" + idx)
                    );
                    return true;
                } catch (InsufficientBalanceException expected) {
                    return false;
                }
            });
        }

        int succeeded = 0;
        int rejected = 0;
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Future<Boolean>> futures = tasks.stream().map(pool::submit).toList();
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            for (Future<Boolean> future : futures) {
                if (future.get(15, TimeUnit.SECONDS)) {
                    succeeded++;
                } else {
                    rejected++;
                }
            }
        }

        assertEquals(3, succeeded);
        assertEquals(17, rejected);
        assertEquals(5_000L, walletService.getMyWallet(sender).balancePaise());
        assertEquals(45_000L, walletService.getMyWallet(recipient).balancePaise());

        WalletReconciliationResponse report = walletService.reconcileAll();
        assertTrue(report.balanced());
        assertEquals(0L, report.closedLoopDriftPaise());
    }

    @Test
    void parallelIdempotentRetriesExecuteTransferStrictlyOnce() throws Exception {
        UUID sender = UUID.randomUUID();
        UUID recipient = UUID.randomUUID();
        seedWalletWithBalance(sender, 80_000L);
        seedWalletWithBalance(recipient, 10_000L);

        int threads = 12;
        String sharedIdempotencyKey = "idem-parallel-" + UUID.randomUUID();
        WalletTransferRequest request = new WalletTransferRequest(recipient, 25_000L, "Retry storm");

        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        List<Callable<WalletTransferResponse>> tasks = new ArrayList<>(threads);

        for (int i = 0; i < threads; i++) {
            tasks.add(() -> {
                ready.countDown();
                assertTrue(start.await(5, TimeUnit.SECONDS));
                return walletService.transfer(sender, sharedIdempotencyKey, request);
            });
        }

        List<WalletTransferResponse> responses = new ArrayList<>(threads);
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            List<Future<WalletTransferResponse>> futures = tasks.stream().map(pool::submit).toList();
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();

            for (Future<WalletTransferResponse> future : futures) {
                responses.add(future.get(15, TimeUnit.SECONDS));
            }
        }

        Set<UUID> groupIds = responses.stream()
                .map(WalletTransferResponse::transactionGroupId)
                .collect(Collectors.toSet());
        assertEquals(1, groupIds.size());

        UUID txGroupId = groupIds.iterator().next();
        List<WalletLedgerEntry> groupEntries = ledgerEntryRepository.findByTransactionGroupIdOrderByEntryTypeAsc(txGroupId);
        assertEquals(2, groupEntries.size());

        assertEquals(55_000L, walletService.getMyWallet(sender).balancePaise());
        assertEquals(35_000L, walletService.getMyWallet(recipient).balancePaise());

        WalletReconciliationResponse report = walletService.reconcileAll();
        assertTrue(report.balanced());
        assertEquals(0L, report.closedLoopDriftPaise());
    }

    private void seedWalletWithBalance(UUID userId, long amountPaise) throws Exception {
        walletService.createWallet(userId);
        if (amountPaise <= 0L) {
            return;
        }
        TopUpOrderResponse order = walletService.createTopUpOrder(
                userId,
                new CreateTopUpOrderRequest(amountPaise, "INR")
        );
        String paymentId = "pay_seed_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String signature = computeRazorpaySignature(order.razorpayOrderId(), paymentId);
        walletService.verifyAndCreditTopUp(
                userId,
                "seed-" + UUID.randomUUID(),
                new VerifyTopUpRequest(order.razorpayOrderId(), paymentId, signature)
        );
    }

    private String computeRazorpaySignature(String orderId, String paymentId) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(EPHEMERAL_RAZORPAY_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal((orderId + "|" + paymentId).getBytes(StandardCharsets.UTF_8));
        return HexFormat.of().formatHex(digest);
    }

    private static String generateEphemeralSecret() {
        byte[] bytes = new byte[48];
        new SecureRandom().nextBytes(bytes);
        return Base64.getEncoder().encodeToString(bytes);
    }
}
