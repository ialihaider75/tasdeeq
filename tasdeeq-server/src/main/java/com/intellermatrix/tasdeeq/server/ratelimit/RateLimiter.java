package com.intellermatrix.tasdeeq.server.ratelimit;

/**
 * Redis-backed token bucket per {@code (scope, key)}, keyed {@code tsq:rl:{scope}:{key}} (spec §7.3).
 */
public interface RateLimiter {

    RateLimitDecision tryConsume(RateLimitScope scope, String key);
}
