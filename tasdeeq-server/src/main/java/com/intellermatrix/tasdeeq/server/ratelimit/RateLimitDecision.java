package com.intellermatrix.tasdeeq.server.ratelimit;

import java.time.Duration;

/**
 * Outcome of a {@link RateLimiter#tryConsume(RateLimitScope, String)} call.
 */
public record RateLimitDecision(boolean allowed, Duration retryAfter) {
}
