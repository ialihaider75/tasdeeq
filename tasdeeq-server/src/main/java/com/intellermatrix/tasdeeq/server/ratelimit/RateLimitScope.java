package com.intellermatrix.tasdeeq.server.ratelimit;

/**
 * The rate-limit scopes {@link RateLimiter} is currently configured for (spec §12.1's
 * {@code tasdeeq.ratelimit.create.*} buckets, FR-19). Lives here, not as bare strings at each
 * call site, for the same reason {@code shared.IdPrefix} replaced bare id-prefix strings: a
 * closed vocabulary shared across module boundaries belongs to one enum, not to whichever
 * caller happens to type it first.
 */
public enum RateLimitScope {

    CREATE_APP("create:app"),
    CREATE_NUMBER("create:number"),
    CREATE_IP("create:ip");

    private final String value;

    RateLimitScope(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
