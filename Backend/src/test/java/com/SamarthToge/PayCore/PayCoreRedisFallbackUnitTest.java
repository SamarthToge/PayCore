package com.SamarthToge.PayCore;

import com.SamarthToge.PayCore.cache.InMemoryDashboardCacheStore;
import com.SamarthToge.PayCore.cache.RedisDashboardCacheStore;
import com.SamarthToge.PayCore.dto.DashboardSummaryResponse;
import com.SamarthToge.PayCore.ratelimit.InMemorySlidingWindowRateLimiter;
import com.SamarthToge.PayCore.ratelimit.RateLimitDecision;
import com.SamarthToge.PayCore.ratelimit.RedisSlidingWindowRateLimiter;
import org.junit.jupiter.api.Test;
import org.springframework.dao.QueryTimeoutException;
import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import tools.jackson.databind.ObjectMapper;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class PayCoreRedisFallbackUnitTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @SuppressWarnings("unchecked")
    void redisDashboardCacheReadsWritesAndFallsBackSafelyOnOutage() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        HashOperations<String, Object, Object> hashOps = mock(HashOperations.class);
        when(redisTemplate.opsForHash()).thenReturn(hashOps);

        InMemoryDashboardCacheStore fallback = new InMemoryDashboardCacheStore();
        RedisDashboardCacheStore cacheStore = new RedisDashboardCacheStore(redisTemplate, objectMapper, fallback);

        UUID userId = UUID.randomUUID();
        YearMonth month = YearMonth.of(2026, 12);
        DashboardSummaryResponse summary = new DashboardSummaryResponse(
                "2026-12", 150_000L, 200_000L, 50_000L, 150_000L,
                100_000L, 25_000L, 1, 10_000L, 0L, 1, List.of(), List.of()
        );

        // Successful Redis write & read
        String serialized = objectMapper.writeValueAsString(summary);
        when(hashOps.get("paycore:dashboard:" + userId, "2026-12")).thenReturn(serialized);

        cacheStore.put(userId, month, summary, Duration.ofMinutes(5));
        verify(hashOps).put("paycore:dashboard:" + userId, "2026-12", serialized);
        verify(redisTemplate).expire("paycore:dashboard:" + userId, Duration.ofMinutes(5));

        Optional<DashboardSummaryResponse> fromRedis = cacheStore.get(userId, month);
        assertTrue(fromRedis.isPresent());
        assertEquals(150_000L, fromRedis.get().totalBalancePaise());

        // Simulated Redis timeout falls back transparently to in-memory store
        when(redisTemplate.opsForHash()).thenThrow(new QueryTimeoutException("Redis unreachable"));
        cacheStore.put(userId, month, summary, Duration.ofMinutes(5));
        Optional<DashboardSummaryResponse> fromFallback = cacheStore.get(userId, month);
        assertTrue(fromFallback.isPresent());
        assertEquals(150_000L, fromFallback.get().totalBalancePaise());

        cacheStore.evictUser(userId);
        assertTrue(fallback.get(userId, month).isEmpty());
    }

    @Test
    @SuppressWarnings("unchecked")
    void redisRateLimiterEvaluatesLuaScriptAndFallsBackOnOutage() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        InMemorySlidingWindowRateLimiter fallback = new InMemorySlidingWindowRateLimiter();
        RedisSlidingWindowRateLimiter limiter = new RedisSlidingWindowRateLimiter(redisTemplate, fallback);

        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(), any(), any(), any()))
                .thenReturn(List.of(1L, 4L, 0L))
                .thenReturn(List.of(0L, 0L, 15L));

        RateLimitDecision allowed = limiter.tryConsume("user:1:api", 5, Duration.ofSeconds(60));
        assertTrue(allowed.allowed());
        assertEquals(4L, allowed.remaining());

        RateLimitDecision throttled = limiter.tryConsume("user:1:api", 5, Duration.ofSeconds(60));
        assertFalse(throttled.allowed());
        assertEquals(15L, throttled.retryAfterSeconds());

        // Simulated Redis failure falls back seamlessly to in-memory sliding window
        when(redisTemplate.execute(any(RedisScript.class), anyList(), anyString(), anyString(), anyString(), anyString()))
                .thenThrow(new QueryTimeoutException("Redis down"));

        RateLimitDecision fallbackFirst = limiter.tryConsume("user:2:api", 1, Duration.ofSeconds(30));
        RateLimitDecision fallbackSecond = limiter.tryConsume("user:2:api", 1, Duration.ofSeconds(30));
        assertTrue(fallbackFirst.allowed());
        assertFalse(fallbackSecond.allowed());
    }

    @Test
    void inMemorySlidingWindowRefillsAfterWindowExpires() {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-23T12:00:00Z"));
        InMemorySlidingWindowRateLimiter limiter = new InMemorySlidingWindowRateLimiter(clock);

        assertTrue(limiter.tryConsume("client:1", 2, Duration.ofSeconds(10)).allowed());
        assertTrue(limiter.tryConsume("client:1", 2, Duration.ofSeconds(10)).allowed());
        assertFalse(limiter.tryConsume("client:1", 2, Duration.ofSeconds(10)).allowed());

        clock.advance(Duration.ofSeconds(11));
        assertTrue(limiter.tryConsume("client:1", 2, Duration.ofSeconds(10)).allowed());
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        MutableClock(Instant initial) {
            this.current = initial;
        }

        void advance(Duration delta) {
            this.current = this.current.plus(delta);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }
}
