package com.intellermatrix.tasdeeq.server.verification.internal.service;

import com.intellermatrix.tasdeeq.server.shared.AesGcmCodeCipher;
import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationEntity;
import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationStatus;
import com.intellermatrix.tasdeeq.server.verification.internal.repository.VerificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Runs once on every application startup to restore {@link VerificationCodeRegistry} from
 * Postgres, which is the durable source of truth for a {@code PENDING} verification's code even
 * though the registry itself lives in Redis (spec §7.3: "if Redis is lost, the code index is
 * rebuilt from PENDING verifications on startup").
 *
 * <p>Without this, a Redis restart, flush, or eviction between a verification being created and
 * its proof arriving would leave that verification permanently unmatchable: Postgres only holds
 * the code AES-GCM encrypted, and nothing else decrypts it to rebuild the Redis entry on its own.
 * Running this unconditionally on every startup (not just after a detected Redis failure) keeps
 * the logic simple and makes it a harmless no-op repeat of existing work on the common case where
 * Redis was never lost at all.
 *
 * <p>A row already past its {@code expires_at} is skipped rather than re-registered -- M1-T6's
 * expiry sweep will flip it to {@code EXPIRED} on its own next tick regardless, so re-indexing a
 * code that's about to be invalidated anyway would be wasted work.
 */
@Component
public class VerificationCodeRegistryRebuilder implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(VerificationCodeRegistryRebuilder.class);

    private final VerificationRepository verificationRepository;
    private final VerificationCodeRegistry codeRegistry;
    private final AesGcmCodeCipher codeCipher;
    private final Clock clock;

    public VerificationCodeRegistryRebuilder(
            VerificationRepository verificationRepository, VerificationCodeRegistry codeRegistry,
            AesGcmCodeCipher codeCipher, Clock clock) {
        this.verificationRepository = verificationRepository;
        this.codeRegistry = codeRegistry;
        this.codeCipher = codeCipher;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        List<VerificationEntity> pending = verificationRepository.findByStatus(VerificationStatus.PENDING);
        Instant now = clock.instant();
        int rebuilt = 0;
        for (VerificationEntity entity : pending) {
            Duration remaining = Duration.between(now, entity.getExpiresAt());
            if (remaining.isNegative() || remaining.isZero()) {
                continue;
            }
            String code = codeCipher.decrypt(entity.getCodeEnc());
            if (codeRegistry.reserve(code, entity.getId(), remaining)) {
                rebuilt++;
            } else {
                // Another still-PENDING row already holds this code -- leaves entity.getId()
                // unmatchable in Redis until M1-T6's expiry sweep catches it, but that's a rare
                // near-TTL-boundary collision, not something to retry here.
                LOG.warn("Could not rebuild verification {}: its code is already held by another verification",
                        entity.getId());
            }
        }
        if (rebuilt > 0) {
            LOG.info("Rebuilt {} verification code(s) in the Redis registry on startup", rebuilt);
        }
    }
}
