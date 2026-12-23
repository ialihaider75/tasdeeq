package com.intellermatrix.tasdeeq.server.gateway.internal.dto;

/** {@code token} is shown exactly once -- only its SHA-256 hash is stored. */
public record CreatePairingTokenResponse(String token) {
}
