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
     * Row-locking read used only by {@code PendingVerificationExpirer}. A plain read-then-write
     * here isn't enough: a concurrent {@code cancel} on the same row can make both sides compute
     * the same next {@code verification_event.seq} before either commits (Hibernate doesn't
     * auto-flush a pending {@code verification} update before a query that only touches
     * {@code verification_event}), causing a duplicate-seq insert failure that has nothing to do
     * with the {@code @Version} column. {@code SELECT ... FOR UPDATE} forces the loser to block
     * until the winner commits, then re-read its already-committed status, so it never reaches
     * that seq computation at all.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from VerificationEntity v where v.id = :id")
    Optional<VerificationEntity> findByIdForUpdate(@Param("id") String id);
}
