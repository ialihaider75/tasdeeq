package com.intellermatrix.tasdeeq.server.verification.internal.repository;

import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationEntity;
import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface VerificationRepository extends JpaRepository<VerificationEntity, String> {

    List<VerificationEntity> findByStatusAndExpiresAtBefore(VerificationStatus status, Instant now);

    List<VerificationEntity> findByStatus(VerificationStatus status);

    /**
     * Row-locking read used by every writer that changes an existing verification's status --
     * {@code VerificationService.cancel} and {@code PendingVerificationExpirer.expireIfStillPending}
     * both go through this, not a plain read. A plain read-then-write isn't enough: two such
     * writers racing the same row can each compute the same next {@code verification_event.seq}
     * before either commits (Hibernate doesn't auto-flush a pending {@code verification} update
     * before a query that only touches {@code verification_event}), causing a duplicate-seq
     * insert failure -- or worse, a Postgres deadlock if only one side locks and the other
     * reaches its own write first. {@code SELECT ... FOR UPDATE} forces the loser to block
     * *before* attempting any write, then re-read the winner's already-committed status, so it
     * never reaches that seq computation at all. Any new status-changing method on an existing
     * row must use this, not {@code findById}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from VerificationEntity v where v.id = :id")
    Optional<VerificationEntity> findByIdForUpdate(@Param("id") String id);
}
