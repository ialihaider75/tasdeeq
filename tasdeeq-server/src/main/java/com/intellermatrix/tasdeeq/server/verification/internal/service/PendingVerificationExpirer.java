package com.intellermatrix.tasdeeq.server.verification.internal.service;

import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationEntity;
import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationEventType;
import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationStatus;
import com.intellermatrix.tasdeeq.server.verification.internal.repository.VerificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

/**
 * Expires one verification, in its own transaction, separate from {@link
 * VerificationService#expirePastDue}'s loop over every due row. A single scheduled sweep can't
 * race itself -- {@code @Scheduled(fixedDelay = ...)} never starts the next tick until the
 * previous one finishes, and nothing in this codebase triggers a second, concurrent sweep. The
 * real race this guards is a {@code cancel} request landing on the same row at the same moment
 * (an HTTP thread and the scheduler thread genuinely do run concurrently): without a transaction
 * per row, one row losing that race would roll back every other row the same sweep tick already
 * committed, since the whole batch would otherwise share one transaction.
 *
 * <p>The lookup uses {@link VerificationRepository#findByIdForUpdate}, not a plain read -- a
 * plain read-then-write isn't enough here, confirmed by running the race repeatedly. See {@link
 * VerificationEventRecorder}'s Javadoc for why: the row lock has to be taken before the event
 * append is even attempted, not just before the status column's own update.
 */
@Service
public class PendingVerificationExpirer {

    private final VerificationRepository verificationRepository;
    private final VerificationEventRecorder eventRecorder;

    PendingVerificationExpirer(VerificationRepository verificationRepository, VerificationEventRecorder eventRecorder) {
        this.verificationRepository = verificationRepository;
        this.eventRecorder = eventRecorder;
    }

    /** Re-checks {@code PENDING} itself -- the row may already have been cancelled, or expired by
     * an earlier row in the same sweep tick's loop, between {@link
     * VerificationService#expirePastDue}'s read and this call actually running. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    boolean expireIfStillPending(String id, Instant now) {
        Optional<VerificationEntity> maybeEntity = verificationRepository.findByIdForUpdate(id);
        if (maybeEntity.isEmpty() || maybeEntity.get().getStatus() != VerificationStatus.PENDING) {
            return false;
        }
        VerificationEntity entity = maybeEntity.get();
        entity.setStatus(VerificationStatus.EXPIRED);
        verificationRepository.save(entity);
        eventRecorder.append(entity, VerificationEventType.EXPIRED, now, Map.of("actor", "system"));
        return true;
    }
}
