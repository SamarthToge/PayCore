package com.SamarthToge.PayCore.service;

import com.SamarthToge.PayCore.exception.IdempotencyConflictException;
import com.SamarthToge.PayCore.model.IdempotencyRecord;
import com.SamarthToge.PayCore.model.IdempotencyStatus;
import com.SamarthToge.PayCore.repository.IdempotencyRecordRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Coordinates idempotent execution across concurrent threads using isolated claim transactions
 * and atomic completion inside the business transaction.
 */
@Component
public class IdempotencyCoordinator {

    private static final int MAX_POLL_ATTEMPTS = 250;
    private static final long POLL_INTERVAL_MS = 20L;
    private static final Duration RECORD_TTL = Duration.ofHours(24);

    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate requiresNewTx;
    private final TransactionTemplate requiredTx;

    public IdempotencyCoordinator(
            IdempotencyRecordRepository idempotencyRecordRepository,
            ObjectMapper objectMapper,
            PlatformTransactionManager transactionManager
    ) {
        this.idempotencyRecordRepository = idempotencyRecordRepository;
        this.objectMapper = objectMapper;

        this.requiresNewTx = new TransactionTemplate(transactionManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        this.requiredTx = new TransactionTemplate(transactionManager);
        this.requiredTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRED);
    }

    /**
     * Executes {@code businessAction} at most once per {@code (userId, operation, rawKey)},
     * replaying the cached response on retries or waiting briefly if a concurrent claim is active.
     */
    public <T> T run(
            UUID userId,
            String operation,
            String rawKey,
            Object requestPayload,
            Class<T> responseType,
            Supplier<T> businessAction
    ) {
        if (rawKey == null || rawKey.isBlank()) {
            throw new IllegalArgumentException("Idempotency-Key header is required");
        }
        String key = rawKey.trim();
        if (key.length() > 128) {
            throw new IllegalArgumentException("Idempotency-Key must be at most 128 characters");
        }

        String requestHash = hashRequest(requestPayload);
        ClaimResolution<T> resolution = acquireOrReplay(userId, operation, key, requestHash, responseType);
        if (resolution.isReplay()) {
            return resolution.replayedResponse();
        }
        return executeWithClaim(resolution.claimedRecordId(), businessAction);
    }

    private <T> ClaimResolution<T> acquireOrReplay(
            UUID userId,
            String operation,
            String key,
            String requestHash,
            Class<T> responseType
    ) {
        for (int attempt = 0; attempt < MAX_POLL_ATTEMPTS; attempt++) {
            ClaimAttempt claim;
            try {
                claim = requiresNewTx.execute(status -> tryClaim(userId, operation, key, requestHash));
            } catch (DataIntegrityViolationException concurrentInsert) {
                continue;
            }

            if (claim == null) {
                continue;
            }
            if (claim.replayPayload() != null) {
                return ClaimResolution.replayed(objectMapper.readValue(claim.replayPayload(), responseType));
            }
            if (claim.acquiredId() != null) {
                return ClaimResolution.acquired(claim.acquiredId());
            }

            sleepBetweenPolls();
        }
        throw new IdempotencyConflictException("Concurrent request with the same Idempotency-Key is still in progress");
    }

    private ClaimAttempt tryClaim(UUID userId, String operation, String key, String requestHash) {
        Optional<IdempotencyRecord> existingOpt = idempotencyRecordRepository
                .findByUserIdAndOperationAndIdempotencyKey(userId, operation, key);

        if (existingOpt.isPresent()) {
            IdempotencyRecord existing = existingOpt.get();
            if (!existing.getRequestHash().equals(requestHash)) {
                throw new IdempotencyConflictException(
                        "Idempotency-Key cannot be reused with a different request payload"
                );
            }
            if (existing.getStatus() == IdempotencyStatus.COMPLETED) {
                return ClaimAttempt.replay(existing.getResponseBody());
            }
            if (existing.getStatus() == IdempotencyStatus.FAILED) {
                throw new IdempotencyConflictException(
                        "Previous request for this Idempotency-Key failed; please use a new key"
                );
            }
            return ClaimAttempt.inProgress();
        }

        IdempotencyRecord created = IdempotencyRecord.builder()
                .userId(userId)
                .operation(operation)
                .idempotencyKey(key)
                .requestHash(requestHash)
                .status(IdempotencyStatus.IN_PROGRESS)
                .responseStatus(200)
                .expiresAt(Instant.now().plus(RECORD_TTL))
                .build();

        IdempotencyRecord saved = idempotencyRecordRepository.saveAndFlush(created);
        return ClaimAttempt.acquired(saved.getId());
    }

    private <T> T executeWithClaim(UUID recordId, Supplier<T> businessAction) {
        try {
            return requiredTx.execute(status -> {
                T result = businessAction.get();
                IdempotencyRecord record = idempotencyRecordRepository.findById(recordId)
                        .orElseThrow(() -> new IllegalStateException("Idempotency claim missing: " + recordId));
                record.setStatus(IdempotencyStatus.COMPLETED);
                record.setResponseStatus(200);
                record.setResponseBody(objectMapper.writeValueAsString(result));
                idempotencyRecordRepository.save(record);
                return result;
            });
        } catch (RuntimeException | Error ex) {
            releaseClaimSafely(recordId);
            throw ex;
        }
    }

    private void releaseClaimSafely(UUID recordId) {
        try {
            requiresNewTx.executeWithoutResult(status ->
                    idempotencyRecordRepository.findById(recordId)
                            .filter(record -> record.getStatus() == IdempotencyStatus.IN_PROGRESS)
                            .ifPresent(idempotencyRecordRepository::delete)
            );
        } catch (RuntimeException ignored) {
            // Preserve the primary business or system exception if claim cleanup fails.
        }
    }

    private String hashRequest(Object payload) {
        try {
            byte[] jsonBytes = objectMapper.writeValueAsString(payload).getBytes(StandardCharsets.UTF_8);
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(jsonBytes);
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", ex);
        }
    }

    private void sleepBetweenPolls() {
        try {
            Thread.sleep(POLL_INTERVAL_MS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for idempotent request completion", ex);
        }
    }

    private record ClaimAttempt(UUID acquiredId, String replayPayload) {
        static ClaimAttempt acquired(UUID id) {
            return new ClaimAttempt(id, null);
        }

        static ClaimAttempt replay(String payload) {
            return new ClaimAttempt(null, payload);
        }

        static ClaimAttempt inProgress() {
            return new ClaimAttempt(null, null);
        }
    }

    private record ClaimResolution<T>(UUID claimedRecordId, T replayedResponse, boolean isReplay) {
        static <T> ClaimResolution<T> acquired(UUID recordId) {
            return new ClaimResolution<>(recordId, null, false);
        }

        static <T> ClaimResolution<T> replayed(T response) {
            return new ClaimResolution<>(null, response, true);
        }
    }
}
