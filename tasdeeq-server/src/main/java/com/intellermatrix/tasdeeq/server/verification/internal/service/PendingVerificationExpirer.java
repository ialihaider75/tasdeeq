package com.intellermatrix.tasdeeq.server.verification.internal.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.intellermatrix.tasdeeq.server.shared.IdGenerator;
import com.intellermatrix.tasdeeq.server.shared.IdPrefix;
import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationEntity;
import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationEventEntity;
import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationEventType;
import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationStatus;
import com.intellermatrix.tasdeeq.server.verification.internal.repository.VerificationEventRepository;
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
 * plain read-then-write isn't enough here. Confirmed by running the race repeatedly: it failed
 * 3 of 5 times with a duplicate {@code verification_event.seq} insert, not an optimistic-lock
 * exception, because both sides can compute the same next seq before either commits. The row
 * lock forces the loser to block until the winner commits and re-read its committed status,
 * so it never reaches that seq computation at all.
 */
@Service
public class PendingVerificationExpirer {

    private final VerificationRepository verificationRepository;
    private final VerificationEventRepository verificationEventRepository;
    private final IdGenerator idGenerator;
    private final ObjectMapper objectMapper;

    PendingVerificationExpirer(
            VerificationRepository verificationRepository, VerificationEventRepository verificationEventRepository,
            IdGenerator idGenerator, ObjectMapper objectMapper) {
        this.verificationRepository = verificationRepository;
        this.verificationEventRepository = verificationEventRepository;
        this.idGenerator = idGenerator;
        this.objectMapper = objectMapper;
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
        appendExpiredEvent(entity, now);
        return true;
    }

    private void appendExpiredEvent(VerificationEntity entity, Instant occurredAt) {
        int seq = verificationEventRepository.countByVerification(entity) + 1;
        String eventId = idGenerator.newId(IdPrefix.EVENT);
        String payloadJson = serializePayload();
        verificationEventRepository.save(
                new VerificationEventEntity(eventId, entity, seq, VerificationEventType.EXPIRED, payloadJson, occurredAt));
    }

    private String serializePayload() {
        try {
            return objectMapper.writeValueAsString(Map.of("actor", "system"));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize verification event payload", e);
        }
    }
}
