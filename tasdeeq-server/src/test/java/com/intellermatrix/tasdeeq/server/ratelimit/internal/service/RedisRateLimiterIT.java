package com.intellermatrix.tasdeeq.server.ratelimit.internal.service;

import com.intellermatrix.tasdeeq.server.ratelimit.RateLimitDecision;
import com.intellermatrix.tasdeeq.server.ratelimit.RateLimiter;
import com.intellermatrix.tasdeeq.server.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@TestPropertySource(properties = {
        "tasdeeq.ratelimit.create.per-app.limit=2",
        "tasdeeq.ratelimit.create.per-app.window=PT1M"
})
class RedisRateLimiterIT extends IntegrationTestSupport {

    @Autowired
    private RateLimiter rateLimiter;

    @Test
    void FR19_allowsUpToLimitThenRejectsWithRetryAfter() {
        RateLimitDecision first = rateLimiter.tryConsume("create:app", "app_1");
        RateLimitDecision second = rateLimiter.tryConsume("create:app", "app_1");
        RateLimitDecision third = rateLimiter.tryConsume("create:app", "app_1");

        assertThat(first.allowed()).isTrue();
        assertThat(second.allowed()).isTrue();
        assertThat(third.allowed()).isFalse();
        assertThat(third.retryAfter()).isPositive();
    }

    @Test
    void FR19_bucketIsPerKeyNotGlobal() {
        rateLimiter.tryConsume("create:app", "app_2");
        rateLimiter.tryConsume("create:app", "app_2");

        RateLimitDecision otherKey = rateLimiter.tryConsume("create:app", "app_3");

        assertThat(otherKey.allowed()).isTrue();
    }

    @Test
    void FR19_rejectsUnknownScope() {
        assertThatThrownBy(() -> rateLimiter.tryConsume("no-such-scope", "app_1"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
