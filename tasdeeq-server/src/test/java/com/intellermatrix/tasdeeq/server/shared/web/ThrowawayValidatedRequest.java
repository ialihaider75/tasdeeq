package com.intellermatrix.tasdeeq.server.shared.web;

import jakarta.validation.constraints.NotBlank;

/** Test-only request DTO probing {@link ProblemDetailExceptionHandler}'s validation mapping. */
public record ThrowawayValidatedRequest(@NotBlank String name) {
}
