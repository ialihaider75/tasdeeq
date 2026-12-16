package com.intellermatrix.tasdeeq.server.verification.internal.entity;

/**
 * Spec §4.5. M1 only ever writes {@code PENDING}, {@code EXPIRED} and {@code CANCELLED} --
 * {@code VERIFIED} and {@code FAILED} are declared now so later milestones that reach them
 * (M2+) don't need a migration-adjacent enum change.
 */
public enum VerificationStatus {
    PENDING,
    VERIFIED,
    EXPIRED,
    FAILED,
    CANCELLED
}
