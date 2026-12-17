package com.intellermatrix.tasdeeq.server.verification.internal.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.intellermatrix.tasdeeq.server.shared.AesGcmCodeCipher;
import com.intellermatrix.tasdeeq.server.shared.ErrorCode;
import com.intellermatrix.tasdeeq.server.shared.IdGenerator;
import com.intellermatrix.tasdeeq.server.shared.IdPrefix;
import com.intellermatrix.tasdeeq.server.shared.PhoneNumbers;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import com.intellermatrix.tasdeeq.server.verification.internal.config.VerificationProperties;
import com.intellermatrix.tasdeeq.server.verification.internal.dto.Channel;
import com.intellermatrix.tasdeeq.server.verification.internal.dto.CreateCommand;
import com.intellermatrix.tasdeeq.server.verification.internal.dto.Platform;
import com.intellermatrix.tasdeeq.server.verification.internal.dto.SupportedLocale;
import com.intellermatrix.tasdeeq.server.verification.internal.dto.VerificationView;
import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationEntity;
import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationEventEntity;
import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationEventType;
import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationStatus;
import com.intellermatrix.tasdeeq.server.verification.internal.repository.VerificationEventRepository;
import com.intellermatrix.tasdeeq.server.verification.internal.repository.VerificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * The verification aggregate: event-sourced state (CLAUDE.md), {@code create}/{@code
 * cancel}/{@code expirePastDue} each append their event and update the projection in one
 * transaction. {@code controller} (M1-T5) only delegates here.
 */
@Service
public class VerificationService {

    private static final Logger LOG = LoggerFactory.getLogger(VerificationService.class);

    private final VerificationRepository verificationRepository;
    private final VerificationEventRepository verificationEventRepository;
    private final CodeGenerator codeGenerator;
    private final AesGcmCodeCipher codeCipher;
    private final IdGenerator idGenerator;
    private final Clock clock;
    private final VerificationProperties verificationProperties;
    private final ObjectMapper objectMapper;
    private final PendingVerificationExpirer pendingVerificationExpirer;

    public VerificationService(
            VerificationRepository verificationRepository, VerificationEventRepository verificationEventRepository,
            CodeGenerator codeGenerator, AesGcmCodeCipher codeCipher, IdGenerator idGenerator, Clock clock,
            VerificationProperties verificationProperties, ObjectMapper objectMapper,
            PendingVerificationExpirer pendingVerificationExpirer) {
        this.verificationRepository = verificationRepository;
        this.verificationEventRepository = verificationEventRepository;
        this.codeGenerator = codeGenerator;
        this.codeCipher = codeCipher;
        this.idGenerator = idGenerator;
        this.clock = clock;
        this.verificationProperties = verificationProperties;
        this.objectMapper = objectMapper;
        this.pendingVerificationExpirer = pendingVerificationExpirer;
    }

    @Transactional
    public VerificationView create(String clientAppId, CreateCommand cmd) {
        String claimedNumber = cmd.claimedNumber() != null ? PhoneNumbers.normalize(cmd.claimedNumber()) : null;
        requireValidChannels(cmd.channels());
        String locale = canonicalizeLocale(cmd.locale());
        requireValidValue(cmd.platform(), Platform::fromValue, "platform");

        String id = idGenerator.newId(IdPrefix.VERIFICATION);
        Instant now = clock.instant();
        Duration ttl = verificationProperties.ttl();
        Instant expiresAt = now.plus(ttl);
        String code = codeGenerator.generate(id, ttl);
        String codeEnc = codeCipher.encrypt(code);

        VerificationEntity entity = new VerificationEntity(
                id, clientAppId, claimedNumber, codeEnc, VerificationStatus.PENDING,
                cmd.externalRef(), locale, expiresAt, now);
        verificationRepository.save(entity);
        appendEvent(entity, VerificationEventType.CREATED, now, Map.of("clientAppId", clientAppId));

        LOG.info("Created verification {} for client app {} (claimed number {})",
                id, clientAppId, PhoneNumbers.mask(claimedNumber));
        return VerificationView.from(entity);
    }

    @Transactional(readOnly = true)
    public VerificationView get(String clientAppId, String id) {
        return VerificationView.from(findOwned(clientAppId, id));
    }

    /**
     * Locks the row ({@link VerificationRepository#findByIdForUpdate}) before deciding anything
     * -- a plain read here raced the expiry sweep into a Postgres deadlock: both sides would
     * independently get far enough to attempt an {@code INSERT} for the same {@code
     * verification_event.seq} before either committed, each then blocking on the other's lock in
     * a cycle. Locking first means the loser blocks *before* attempting any write at all, then
     * re-reads the winner's already-committed status and simply reports it's not pending anymore
     * -- never racing to insert the same event twice.
     */
    @Transactional
    public VerificationView cancel(String clientAppId, String id) {
        VerificationEntity entity = findOwnedForUpdate(clientAppId, id);
        if (entity.getStatus() != VerificationStatus.PENDING) {
            LOG.warn("Rejected cancel for verification {}: not pending (status={})", id, entity.getStatus());
            throw new TsqApiException(
                    HttpStatus.CONFLICT, ErrorCode.VERIFICATION_NOT_PENDING, "Verification is not pending");
        }
        entity.setStatus(VerificationStatus.CANCELLED);
        verificationRepository.save(entity);
        appendEvent(entity, VerificationEventType.CANCELLED, clock.instant(), Map.of("clientAppId", clientAppId));

        LOG.info("Cancelled verification {}", id);
        return VerificationView.from(entity);
    }

    /**
     * Each row is expired in its own transaction, via {@link PendingVerificationExpirer}, not all
     * rows in one: holding one row's lock for the whole batch would make a concurrent {@code
     * cancel} on an already-processed row wait out the entire remaining sweep for no reason, and
     * one row's unexpected failure would roll back every other row this tick already committed.
     * No {@code ObjectOptimisticLockingFailureException} catch is needed here -- {@link
     * PendingVerificationExpirer#expireIfStillPending} and {@link #cancel} both lock the row
     * before deciding anything, so whichever one loses the race always blocks until the winner
     * fully commits, then sees the winner's result and acts on that; it never reaches a write of
     * its own that a version check could reject.
     */
    @Transactional(readOnly = true)
    public int expirePastDue(Instant now) {
        List<VerificationEntity> dueRows =
                verificationRepository.findByStatusAndExpiresAtBefore(VerificationStatus.PENDING, now);
        int expiredCount = 0;
        for (VerificationEntity dueRow : dueRows) {
            if (pendingVerificationExpirer.expireIfStillPending(dueRow.getId(), now)) {
                expiredCount++;
            }
        }
        if (expiredCount == 0) {
            LOG.debug("No verifications past due");
        } else {
            LOG.info("Expired {} verification(s) past due", expiredCount);
        }
        return expiredCount;
    }

    private VerificationEntity findOwned(String clientAppId, String id) {
        return verificationRepository.findById(id)
                .filter(entity -> entity.getClientAppId().equals(clientAppId))
                .orElseThrow(() -> notFound(clientAppId, id));
    }

    private VerificationEntity findOwnedForUpdate(String clientAppId, String id) {
        return verificationRepository.findByIdForUpdate(id)
                .filter(entity -> entity.getClientAppId().equals(clientAppId))
                .orElseThrow(() -> notFound(clientAppId, id));
    }

    private TsqApiException notFound(String clientAppId, String id) {
        LOG.warn("Verification {} not found for client app {}", id, clientAppId);
        return new TsqApiException(HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND, "No such verification");
    }

    private void appendEvent(
            VerificationEntity entity, VerificationEventType type, Instant occurredAt, Map<String, Object> payload) {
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

    private void requireValidChannels(List<String> channels) {
        if (channels == null) {
            return;
        }
        for (String channel : channels) {
            if (channel == null) {
                throw new TsqApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, "Invalid channels: null");
            }
            requireValidValue(channel, Channel::fromValue, "channels");
        }
    }

    private void requireValidValue(String value, Function<String, Optional<?>> lookup, String field) {
        if (value == null) {
            return;
        }
        if (lookup.apply(value).isEmpty()) {
            throw new TsqApiException(
                    HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, String.format("Invalid %s: %s", field, value));
        }
    }

    /**
     * Like {@link #requireValidValue}, but also returns the enum's canonical {@code name()} so
     * storage doesn't preserve whatever case the caller happened to submit (e.g. {@code "ur"}
     * and {@code "UR"} both validate, but only one should ever be persisted).
     */
    private String canonicalizeLocale(String locale) {
        if (locale == null) {
            return null;
        }
        return SupportedLocale.fromValue(locale)
                .map(Enum::name)
                .orElseThrow(() -> new TsqApiException(
                        HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED,
                        String.format("Invalid locale: %s", locale)));
    }
}
