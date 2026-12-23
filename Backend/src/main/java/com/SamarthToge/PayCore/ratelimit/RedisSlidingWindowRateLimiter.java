package com.SamarthToge.PayCore.ratelimit;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

/**
 * Atomic Redis sorted-set Lua sliding-window rate limiter with safe in-memory fallback.
 */
@Slf4j
@Primary
@Component
@ConditionalOnProperty(name = "paycore.redis.enabled", havingValue = "true")
public class RedisSlidingWindowRateLimiter implements RateLimiter {

    private static final String KEY_PREFIX = "paycore:ratelimit:";

    @SuppressWarnings("rawtypes")
    private static final DefaultRedisScript<List> SLIDING_WINDOW_SCRIPT = createScript();

    private final StringRedisTemplate redisTemplate;
    private final InMemorySlidingWindowRateLimiter fallbackRateLimiter;

    public RedisSlidingWindowRateLimiter(
            StringRedisTemplate redisTemplate,
            InMemorySlidingWindowRateLimiter fallbackRateLimiter
    ) {
        this.redisTemplate = redisTemplate;
        this.fallbackRateLimiter = fallbackRateLimiter;
    }

    @Override
    @SuppressWarnings("unchecked")
    public RateLimitDecision tryConsume(String key, int maxRequests, Duration window) {
        long nowMillis = System.currentTimeMillis();
        long windowMillis = Math.max(1L, window.toMillis());
        String member = nowMillis + ":" + UUID.randomUUID();
        String redisKey = KEY_PREFIX + key;

        try {
            List<Long> result = redisTemplate.execute(
                    SLIDING_WINDOW_SCRIPT,
                    Collections.singletonList(redisKey),
                    String.valueOf(nowMillis),
                    String.valueOf(windowMillis),
                    String.valueOf(maxRequests),
                    member
            );

            if (result == null || result.size() < 3) {
                return fallbackRateLimiter.tryConsume(key, maxRequests, window);
            }

            boolean allowed = result.get(0) == 1L;
            long remaining = Math.max(0L, result.get(1));
            long retryAfterSeconds = Math.max(0L, result.get(2));
            return new RateLimitDecision(allowed, maxRequests, remaining, retryAfterSeconds);
        } catch (DataAccessException ex) {
            log.warn("Redis rate limiter unavailable for key={}, falling back to in-memory limiter: {}",
                    key, ex.getMessage());
            return fallbackRateLimiter.tryConsume(key, maxRequests, window);
        }
    }

    @SuppressWarnings("rawtypes")
    private static DefaultRedisScript<List> createScript() {
        DefaultRedisScript<List> script = new DefaultRedisScript<>();
        script.setResultType(List.class);
        script.setScriptText("""
                local key = KEYS[1]
                local now = tonumber(ARGV[1])
                local window_ms = tonumber(ARGV[2])
                local limit = tonumber(ARGV[3])
                local member = ARGV[4]
                local cutoff = now - window_ms

                redis.call('ZREMRANGEBYSCORE', key, '-inf', cutoff)
                local count = redis.call('ZCARD', key)
                if count < limit then
                    redis.call('ZADD', key, now, member)
                    redis.call('PEXPIRE', key, window_ms)
                    return {1, limit - count - 1, 0}
                end

                local oldest = redis.call('ZRANGE', key, 0, 0, 'WITHSCORES')
                local retry_ms = window_ms
                if #oldest >= 2 then
                    retry_ms = math.max(1, (tonumber(oldest[2]) + window_ms) - now)
                end
                redis.call('PEXPIRE', key, window_ms)
                return {0, 0, math.ceil(retry_ms / 1000)}
                """);
        return script;
    }
}
