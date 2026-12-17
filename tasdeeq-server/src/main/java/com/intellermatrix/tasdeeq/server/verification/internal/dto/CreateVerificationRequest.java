package com.intellermatrix.tasdeeq.server.verification.internal.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.List;

/** Every field optional (FR-1); {@code VerificationService} validates {@code channels}/{@code
 * locale}/{@code platform} against their enum vocabularies. The container element constraint on
 * {@code channels} rejects a {@code null}/blank entry at the HTTP boundary (standard Bean
 * Validation 400); {@code VerificationService} keeps its own null-element check too, as a
 * defense-in-depth guard for callers that invoke the service directly and so never go through
 * {@code @Valid}. */
public record CreateVerificationRequest(
        String claimedNumber, List<@NotBlank String> channels, String externalRef, String locale, String platform) {

    public CreateCommand toCommand() {
        return new CreateCommand(claimedNumber, channels, externalRef, locale, platform);
    }
}
