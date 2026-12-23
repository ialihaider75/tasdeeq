package com.intellermatrix.tasdeeq.server.gateway.internal.dto;

import jakarta.validation.constraints.NotBlank;

public record PairRequest(
        @NotBlank String token, @NotBlank String gatewayNumber, String appVersion, String androidVersion) {
}
