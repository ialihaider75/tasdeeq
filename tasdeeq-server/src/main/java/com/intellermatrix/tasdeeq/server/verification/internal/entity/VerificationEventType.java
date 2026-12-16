package com.intellermatrix.tasdeeq.server.verification.internal.entity;

/**
 * Spec §7.2's full event vocabulary. M1 only ever appends {@code CREATED}, {@code CANCELLED} and
 * {@code EXPIRED} -- the rest are declared now so later milestones (M2+ matching, M5 fallback,
 * M6 WhatsApp) don't need an enum change alongside their own work.
 */
public enum VerificationEventType {
    CREATED,
    INSTRUCTIONS_ISSUED,
    PROOF_RECEIVED,
    SENDER_MISMATCH,
    CODE_CHECK_FAILED,
    FALLBACK_SENT,
    VERIFIED,
    EXPIRED,
    FAILED,
    CANCELLED
}
