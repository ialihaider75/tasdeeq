package com.intellermatrix.tasdeeq.server.verification.internal.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.intellermatrix.tasdeeq.server.shared.IdGenerator;
import com.intellermatrix.tasdeeq.server.shared.IdPrefix;
import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationEntity;
import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationEventEntity;
import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationEventType;
import com.intellermatrix.tasdeeq.server.verification.internal.repository.VerificationEventRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;

/**
 * The one place {@code seq} is assigned for a new {@code verification_event} row -- {@code
 * create}/{@code cancel} (in {@link VerificationService}) and {@code expireIfStillPending} (in
 * {@link PendingVerificationExpirer}) all go through this, rather than each repeating the same
 * "count existing events, add one, insert" logic.
 *
 * <p><b>That count-then-insert isn't atomic.</b> If two callers run it concurrently for the same
 * verification before either commits, both can compute the same {@code seq} and collide on the
 * unique {@code (verification_id, seq)} constraint -- confirmed by repeatedly racing {@code
 * cancel} against the expiry sweep during M1-T6's development; it failed most runs. <b>Any caller
 * appending an event for an existing row must hold that row's {@code PESSIMISTIC_WRITE} lock
 * (via {@link com.intellermatrix.tasdeeq.server.verification.internal.repository.VerificationRepository#findByIdForUpdate})
 * before calling this</b> -- {@code cancel} and {@code expireIfStillPending} both do. {@code
 * create} is the one exception: it's appending the first event for a brand-new row with a fresh
 * ULID, which no concurrent caller can reference yet, so there's nothing to race.
 */
@Service
public class VerificationEventRecorder {

    private final VerificationEventRepository verificationEventRepository;
    private final IdGenerator idGenerator;
    private final ObjectMapper objectMapper;

    VerificationEventRecorder(
            VerificationEventRepository verificationEventRepository, IdGenerator idGenerator,
            ObjectMapper objectMapper) {
        this.verificationEventRepository = verificationEventRepository;
        this.idGenerator = idGenerator;
        this.objectMapper = objectMapper;
    }

    void append(VerificationEntity entity, VerificationEventType type, Instant occurredAt, Map<String, Object> payload) {
        int seq = verificationEventRepository.countByVerification(entity) + 1;
        String eventId = idGenerator.newId(IdPrefix.EVENT);
        String payloadJson = serializePayload(payload);
        verificationEventRepository.save(
                new VerificationEventEntity(eventId, entity, seq, type, payloadJson, occurredAt));
    }

    private String serializePayload(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Failed to serialize verification event payload", e);
        }
    }
}
