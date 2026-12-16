package com.intellermatrix.tasdeeq.server.ratelimit.internal;

import com.intellermatrix.tasdeeq.server.ratelimit.RateLimitDecision;
import com.intellermatrix.tasdeeq.server.ratelimit.RateLimiter;
import com.intellermatrix.tasdeeq.server.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

@TestPropertySource(properties = {
        "tasdeeq.ratelimit.create.per-app.limit=2",
        "tasdeeq.ratelimit.create.per-app.window=PT1M"
})
class RedisRateLimiterIT extends IntegrationTestSupport {

    @Autowired
    private RateLimiter rateLimiter;

    @Test
    void FR7_allowsUpToLimitThenRejectsWithRetryAfter() {
        RateLimitDecision first = rateLimiter.tryConsume("create:app", "app_1");
        RateLimitDecision second = rateLimiter.tryConsume("create:app", "app_1");
        RateLimitDecision third = rateLimiter.tryConsume("create:app", "app_1");

        assertThat(first.allowed()).isTrue();
        assertThat(second.allowed()).isTrue();
        assertThat(third.allowed()).isFalse();
        assertThat(third.retryAfter()).isPositive();
    }

    @Test
    void FR7_bucketIsPerKeyNotGlobal() {
        rateLimiter.tryConsume("create:app", "app_2");
        rateLimiter.tryConsume("create:app", "app_2");

        RateLimitDecision otherKey = rateLimiter.tryConsume("create:app", "app_3");

        assertThat(otherKey.allowed()).isTrue();
    }
}
