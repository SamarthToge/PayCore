package com.SamarthToge.PayCore.cache;

import com.SamarthToge.PayCore.dto.DashboardSummaryResponse;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory TTL cache for local/H2 runs and Redis fallback resilience.
 */
@Component
public class InMemoryDashboardCacheStore implements DashboardCacheStore {

    private final ConcurrentHashMap<UUID, ConcurrentHashMap<YearMonth, CacheEntry>> store = new ConcurrentHashMap<>();

    @Override
    public Optional<DashboardSummaryResponse> get(UUID userId, YearMonth month) {
        ConcurrentHashMap<YearMonth, CacheEntry> userMonths = store.get(userId);
        if (userMonths == null) {
            return Optional.empty();
        }
        CacheEntry entry = userMonths.get(month);
        if (entry == null) {
            return Optional.empty();
        }
        if (Instant.now().isAfter(entry.expiresAt())) {
            userMonths.remove(month, entry);
            return Optional.empty();
        }
        return Optional.of(entry.value());
    }

    @Override
    public void put(UUID userId, YearMonth month, DashboardSummaryResponse summary, Duration ttl) {
        store.computeIfAbsent(userId, ignored -> new ConcurrentHashMap<>())
                .put(month, new CacheEntry(summary, Instant.now().plus(ttl)));
    }

    @Override
    public void evictUser(UUID userId) {
        store.remove(userId);
    }

    private record CacheEntry(DashboardSummaryResponse value, Instant expiresAt) {
    }
}
