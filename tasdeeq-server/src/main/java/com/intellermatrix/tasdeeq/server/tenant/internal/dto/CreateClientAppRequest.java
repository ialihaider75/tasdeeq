package com.intellermatrix.tasdeeq.server.tenant.internal.dto;

import jakarta.validation.constraints.NotBlank;

public record CreateClientAppRequest(@NotBlank String name, @NotBlank String displayName) {
}
