package com.SamarthToge.PayCore.ratelimit;

import java.time.Duration;

/**
 * Sliding-window rate limiter contract for API and wallet mutation throttling.
 */
public interface RateLimiter {

    RateLimitDecision tryConsume(String key, int maxRequests, Duration window);
}
