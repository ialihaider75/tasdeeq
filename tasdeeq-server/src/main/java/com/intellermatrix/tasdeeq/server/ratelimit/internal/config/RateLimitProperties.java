package com.intellermatrix.tasdeeq.server.ratelimit.internal.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "tasdeeq.ratelimit.create")
public record RateLimitProperties(BucketConfig perApp, BucketConfig perNumber, BucketConfig perIp) {

    public record BucketConfig(int limit, Duration window) {
    }
}
