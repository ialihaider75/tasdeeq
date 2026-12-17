package com.intellermatrix.tasdeeq.server.verification.internal.dto;

import java.time.Instant;
import java.util.List;

/** The public HTTP shape (M1-design.md). {@code instructions} is always empty in M1 -- declared
 * now so the contract doesn't change shape again once {@code channel} starts building real ones. */
public record VerificationResponse(
        String id, String status, Instant expiresAt, String claimedNumber, String externalRef,
        List<InstructionResponse> instructions) {

    public static VerificationResponse from(VerificationView view) {
        return new VerificationResponse(
                view.id(), view.status(), view.expiresAt(), view.claimedNumber(), view.externalRef(), List.of());
    }
}
