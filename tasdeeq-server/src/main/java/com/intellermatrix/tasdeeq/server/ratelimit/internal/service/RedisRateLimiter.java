package com.intellermatrix.tasdeeq.server.ratelimit.internal.service;

import com.intellermatrix.tasdeeq.server.ratelimit.RateLimitDecision;
import com.intellermatrix.tasdeeq.server.ratelimit.RateLimitScope;
import com.intellermatrix.tasdeeq.server.ratelimit.RateLimiter;
import com.intellermatrix.tasdeeq.server.ratelimit.internal.config.RateLimitProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Fixed-window counter keyed {@code tsq:rl:{scope}:{key}} (spec §7.3), atomic via a Lua script so
 * concurrent requests for the same key never race past the limit.
 */
@Component
public class RedisRateLimiter implements RateLimiter {

    private static final Logger LOG = LoggerFactory.getLogger(RedisRateLimiter.class);

    private final StringRedisTemplate redisTemplate;
    private final RedisScript<List<Long>> tokenBucketScript;
    private final Map<RateLimitScope, RateLimitProperties.BucketConfig> bucketsByScope;

    public RedisRateLimiter(StringRedisTemplate redisTemplate, RateLimitProperties properties) {
        this.redisTemplate = redisTemplate;
        this.tokenBucketScript = loadScript();
        this.bucketsByScope = Map.of(
                RateLimitScope.CREATE_APP, properties.perApp(),
                RateLimitScope.CREATE_NUMBER, properties.perNumber(),
                RateLimitScope.CREATE_IP, properties.perIp());
    }

    @SuppressWarnings("unchecked")
    private static RedisScript<List<Long>> loadScript() {
        DefaultRedisScript<List<Long>> script = new DefaultRedisScript<>();
        script.setLocation(new ClassPathResource("ratelimit-token-bucket.lua"));
        // Generics are erased at runtime, so Class<List<Long>> and Class<List> are the same
        // object — this cast is the one place that erasure gap has to be bridged explicitly.
        script.setResultType((Class<List<Long>>) (Class<?>) List.class);
        return script;
    }

    @Override
    public RateLimitDecision tryConsume(RateLimitScope scope, String key) {
        RateLimitProperties.BucketConfig bucket = bucketsByScope.get(scope);
        if (bucket == null) {
            // Can't happen today -- bucketsByScope covers every RateLimitScope value -- but stays
            // as a guard against a future scope being added to the enum without a matching entry
            // here (and in RateLimitProperties) in the same change.
            throw new IllegalArgumentException(String.format("No bucket configured for rate-limit scope: %s", scope));
        }

        String redisKey = String.format("tsq:rl:%s:%s", scope.value(), key);
        List<Long> result = redisTemplate.execute(tokenBucketScript, List.of(redisKey),
                String.valueOf(bucket.window().toSeconds()));

        long count = result.get(0);
        long ttlMillis = result.get(1);
        boolean allowed = count <= bucket.limit();

        if (allowed) {
            LOG.debug("Rate limit check passed: scope={} count={} limit={}", scope, count, bucket.limit());
            return new RateLimitDecision(true, Duration.ZERO);
        }

        LOG.warn("Rate limit exceeded: scope={} count={} limit={}", scope, count, bucket.limit());
        return new RateLimitDecision(false, Duration.ofMillis(ttlMillis));
    }
}
