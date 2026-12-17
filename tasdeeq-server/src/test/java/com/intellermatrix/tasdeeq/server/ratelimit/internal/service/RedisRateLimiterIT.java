package com.intellermatrix.tasdeeq.server.ratelimit.internal.service;

import com.intellermatrix.tasdeeq.server.ratelimit.RateLimitDecision;
import com.intellermatrix.tasdeeq.server.ratelimit.RateLimitScope;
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
    void FR19_allowsUpToLimitThenRejectsWithRetryAfter() {
        RateLimitDecision first = rateLimiter.tryConsume(RateLimitScope.CREATE_APP, "app_1");
        RateLimitDecision second = rateLimiter.tryConsume(RateLimitScope.CREATE_APP, "app_1");
        RateLimitDecision third = rateLimiter.tryConsume(RateLimitScope.CREATE_APP, "app_1");

        assertThat(first.allowed()).isTrue();
        assertThat(second.allowed()).isTrue();
        assertThat(third.allowed()).isFalse();
        assertThat(third.retryAfter()).isPositive();
    }

    @Test
    void FR19_bucketIsPerKeyNotGlobal() {
        rateLimiter.tryConsume(RateLimitScope.CREATE_APP, "app_2");
        rateLimiter.tryConsume(RateLimitScope.CREATE_APP, "app_2");

        RateLimitDecision otherKey = rateLimiter.tryConsume(RateLimitScope.CREATE_APP, "app_3");

        assertThat(otherKey.allowed()).isTrue();
    }

    // FR19_rejectsUnknownScope (an arbitrary String scope) is gone, not just updated: tryConsume
    // now takes RateLimitScope, so passing something not in that enum is a compile error, not a
    // runtime IllegalArgumentException -- strictly stronger coverage than the test it replaces.
}
