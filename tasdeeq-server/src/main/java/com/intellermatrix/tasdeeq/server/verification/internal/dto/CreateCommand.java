package com.intellermatrix.tasdeeq.server.verification.internal.dto;

import java.util.List;

/**
 * All fields optional (FR-1). {@code channels} and {@code platform} are validated against their
 * enums but not acted on in M1 -- neither is stored on {@link
 * com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationEntity}, since real
 * instructions only start building in M2 (M1-design.md non-goal).
 */
public record CreateCommand(
        String claimedNumber, List<String> channels, String externalRef, String locale, String platform) {
}
