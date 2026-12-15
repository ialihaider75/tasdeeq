package com.intellermatrix.tasdeeq.server.shared;

import org.springframework.http.HttpStatus;

import java.time.Duration;

public class RateLimitedException extends TsqApiException {

    private final Duration retryAfter;

    public RateLimitedException(Duration retryAfter) {
        super(HttpStatus.TOO_MANY_REQUESTS, ErrorCode.RATE_LIMITED, "Rate limit exceeded");
        this.retryAfter = retryAfter;
    }

    public Duration retryAfter() {
        return retryAfter;
    }
}
