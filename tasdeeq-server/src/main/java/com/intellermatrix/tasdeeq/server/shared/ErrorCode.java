package com.intellermatrix.tasdeeq.server.shared;

/**
 * Stable error codes (spec §8.6), plus additions not in the spec's own table: UNAUTHORIZED
 * (authentication itself has no code there), NOT_FOUND (generic cross-tenant-safe "no such
 * resource"), CLIENT_APP_NAME_TAKEN (M1-T2's name-uniqueness decision), VALIDATION_FAILED
 * (request-body validation, e.g. a missing required field), PAIRING_TOKEN_INVALID (M2-T1's
 * uniform response for an unknown or already-used device pairing token -- same cross-tenant-safe
 * reasoning as NOT_FOUND), DEVICE_LABEL_TAKEN (a device label already held by either a still-
 * pending pairing token or an existing device -- same name-uniqueness shape as
 * CLIENT_APP_NAME_TAKEN, covering two different underlying constraints), GATEWAY_NUMBER_TAKEN
 * (a gateway_number already held by another device -- two physical SIMs can never share one
 * real MSISDN), and INTERNAL_ERROR (the catch-all so no exception ever escapes without this
 * project's one RFC 9457 shape).
 */
public enum ErrorCode {

    INVALID_NUMBER("invalid_number"),
    VERIFICATION_NOT_PENDING("verification_not_pending"),
    RATE_LIMITED("rate_limited"),
    UNAUTHORIZED("unauthorized"),
    NOT_FOUND("not_found"),
    CLIENT_APP_NAME_TAKEN("client_app_name_taken"),
    VALIDATION_FAILED("validation_failed"),
    PAIRING_TOKEN_INVALID("pairing_token_invalid"),
    DEVICE_LABEL_TAKEN("device_label_taken"),
    GATEWAY_NUMBER_TAKEN("gateway_number_taken"),
    INTERNAL_ERROR("internal_error");

    private final String code;

    ErrorCode(String code) {
        this.code = code;
    }

    public String code() {
        return code;
    }
}
