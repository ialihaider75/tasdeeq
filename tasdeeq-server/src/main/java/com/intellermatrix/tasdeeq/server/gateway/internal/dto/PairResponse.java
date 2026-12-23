package com.intellermatrix.tasdeeq.server.gateway.internal.dto;

/** {@code credential} is shown exactly once -- only its SHA-256 hash is stored. */
public record PairResponse(String deviceId, String credential) {
}
