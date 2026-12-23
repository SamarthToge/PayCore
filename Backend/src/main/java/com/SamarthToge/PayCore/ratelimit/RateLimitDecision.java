package com.SamarthToge.PayCore.ratelimit;

/**
 * Outcome of evaluating a request against a sliding-window rate limit bucket.
 */
public record RateLimitDecision(
        boolean allowed,
        long limit,
        long remaining,
        long retryAfterSeconds
) {
}
