package com.intellermatrix.tasdeeq.server.verification.internal.dto;

import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationEntity;

import java.time.Instant;

/** Everything the HTTP layer (M1-T5) needs -- no entity ever crosses that boundary. */
public record VerificationView(
        String id, String status, Instant expiresAt, String claimedNumber, String externalRef) {

    public static VerificationView from(VerificationEntity entity) {
        return new VerificationView(
                entity.getId(), entity.getStatus().name(), entity.getExpiresAt(),
                entity.getClaimedNumber(), entity.getExternalRef());
    }
}
