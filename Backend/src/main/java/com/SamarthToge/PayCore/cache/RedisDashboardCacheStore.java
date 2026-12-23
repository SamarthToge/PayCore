package com.SamarthToge.PayCore.cache;

import com.SamarthToge.PayCore.dto.DashboardSummaryResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.time.YearMonth;
import java.util.Optional;
import java.util.UUID;

/**
 * Redis Hash cache-aside store for dashboard summaries with safe in-memory fallback on Redis errors.
 */
@Slf4j
@Primary
@Component
@ConditionalOnProperty(name = "paycore.redis.enabled", havingValue = "true")
@RequiredArgsConstructor
public class RedisDashboardCacheStore implements DashboardCacheStore {

    private static final String KEY_PREFIX = "paycore:dashboard:";

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;
    private final InMemoryDashboardCacheStore fallbackStore;

    @Override
    public Optional<DashboardSummaryResponse> get(UUID userId, YearMonth month) {
        String key = userKey(userId);
        try {
            Object raw = redisTemplate.opsForHash().get(key, month.toString());
            if (raw == null) {
                return Optional.empty();
            }
            return Optional.of(objectMapper.readValue(raw.toString(), DashboardSummaryResponse.class));
        } catch (RuntimeException ex) {
            log.warn("Redis dashboard cache read failed for user={}, falling back to in-memory cache: {}",
                    userId, ex.getMessage());
            return fallbackStore.get(userId, month);
        }
    }

    @Override
    public void put(UUID userId, YearMonth month, DashboardSummaryResponse summary, Duration ttl) {
        String key = userKey(userId);
        try {
            String json = objectMapper.writeValueAsString(summary);
            redisTemplate.opsForHash().put(key, month.toString(), json);
            redisTemplate.expire(key, ttl);
        } catch (RuntimeException ex) {
            log.warn("Redis dashboard cache write failed for user={}, storing in fallback cache: {}",
                    userId, ex.getMessage());
            fallbackStore.put(userId, month, summary, ttl);
        }
    }

    @Override
    public void evictUser(UUID userId) {
        fallbackStore.evictUser(userId);
        try {
            redisTemplate.delete(userKey(userId));
        } catch (DataAccessException ex) {
            log.warn("Redis dashboard cache eviction failed for user={}: {}", userId, ex.getMessage());
        }
    }

    private String userKey(UUID userId) {
        return KEY_PREFIX + userId;
    }
}
