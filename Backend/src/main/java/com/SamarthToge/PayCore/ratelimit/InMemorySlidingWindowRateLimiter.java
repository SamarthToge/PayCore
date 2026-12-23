package com.SamarthToge.PayCore.ratelimit;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe in-memory sliding-window log rate limiter used in H2/local runs and Redis outage fallback.
 */
@Component
public class InMemorySlidingWindowRateLimiter implements RateLimiter {

    private final ConcurrentHashMap<String, Deque<Long>> buckets = new ConcurrentHashMap<>();
    private final Clock clock;

    @Autowired
    public InMemorySlidingWindowRateLimiter() {
        this(Clock.systemUTC());
    }

    public InMemorySlidingWindowRateLimiter(Clock clock) {
        this.clock = clock;
    }

    @Override
    public RateLimitDecision tryConsume(String key, int maxRequests, Duration window) {
        long nowMillis = clock.millis();
        long windowMillis = Math.max(1L, window.toMillis());
        long cutoffMillis = nowMillis - windowMillis;

        Deque<Long> timestamps = buckets.computeIfAbsent(key, ignored -> new ArrayDeque<>());
        synchronized (timestamps) {
            while (!timestamps.isEmpty() && timestamps.peekFirst() <= cutoffMillis) {
                timestamps.pollFirst();
            }

            if (timestamps.size() < maxRequests) {
                timestamps.addLast(nowMillis);
                long remaining = Math.max(0L, maxRequests - timestamps.size());
                return new RateLimitDecision(true, maxRequests, remaining, 0L);
            }

            Long oldest = timestamps.peekFirst();
            long waitMillis = oldest == null ? windowMillis : Math.max(1L, (oldest + windowMillis) - nowMillis);
            long retryAfterSeconds = Math.max(1L, (waitMillis + 999L) / 1000L);
            return new RateLimitDecision(false, maxRequests, 0L, retryAfterSeconds);
        }
    }

    public void resetAll() {
        buckets.clear();
    }
}
