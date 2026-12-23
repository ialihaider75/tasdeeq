package com.intellermatrix.tasdeeq.server.gateway.internal.dto;

import jakarta.validation.constraints.NotBlank;

public record CreatePairingTokenRequest(@NotBlank String label) {
}
