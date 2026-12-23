package com.intellermatrix.tasdeeq.server.gateway.internal.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** {@code device_pairing_token.label} is {@code VARCHAR(100)} -- {@code @Size} keeps an
 * oversized value from ever reaching the DB as an ambiguous truncation error. */
public record CreatePairingTokenRequest(@NotBlank @Size(max = 100) String label) {
}
