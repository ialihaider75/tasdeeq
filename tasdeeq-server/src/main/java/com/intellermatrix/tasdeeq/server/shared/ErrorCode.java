package com.intellermatrix.tasdeeq.server.shared;

/**
 * Stable error codes (spec §8.6), plus additions not in the spec's own table: UNAUTHORIZED
 * (authentication itself has no code there), NOT_FOUND (generic cross-tenant-safe "no such
 * resource"), and CLIENT_APP_NAME_TAKEN (M1-T2's name-uniqueness decision).
 */
public enum ErrorCode {

    INVALID_NUMBER("invalid_number"),
    VERIFICATION_NOT_PENDING("verification_not_pending"),
    RATE_LIMITED("rate_limited"),
    UNAUTHORIZED("unauthorized"),
    NOT_FOUND("not_found"),
    CLIENT_APP_NAME_TAKEN("client_app_name_taken");

    private final String code;

    ErrorCode(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
