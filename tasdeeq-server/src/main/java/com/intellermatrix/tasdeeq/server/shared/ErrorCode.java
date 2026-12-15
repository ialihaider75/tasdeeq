package com.intellermatrix.tasdeeq.server.shared;

/**
 * Stable error codes (spec §8.6), plus the two M1-design.md additions not in the spec's own
 * table: UNAUTHORIZED (authentication itself has no code there) and NOT_FOUND (generic
 * cross-tenant-safe "no such resource").
 */
public enum ErrorCode {

    INVALID_NUMBER("invalid_number"),
    VERIFICATION_NOT_PENDING("verification_not_pending"),
    RATE_LIMITED("rate_limited"),
    UNAUTHORIZED("unauthorized"),
    NOT_FOUND("not_found");

    private final String code;

    ErrorCode(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
