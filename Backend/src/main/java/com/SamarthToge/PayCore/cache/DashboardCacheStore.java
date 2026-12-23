package com.SamarthToge.PayCore.cache;

import com.SamarthToge.PayCore.dto.DashboardSummaryResponse;

import java.time.Duration;
import java.time.YearMonth;
import java.util.Optional;
import java.util.UUID;

/**
 * Cache-aside store abstraction for per-user monthly dashboard summaries.
 */
public interface DashboardCacheStore {

    Optional<DashboardSummaryResponse> get(UUID userId, YearMonth month);

    void put(UUID userId, YearMonth month, DashboardSummaryResponse summary, Duration ttl);

    void evictUser(UUID userId);
}
