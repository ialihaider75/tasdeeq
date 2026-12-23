package com.intellermatrix.tasdeeq.server.gateway.internal.service;

import com.intellermatrix.tasdeeq.server.gateway.internal.dto.CreatePairingTokenResponse;
import com.intellermatrix.tasdeeq.server.gateway.internal.dto.PairResponse;
import com.intellermatrix.tasdeeq.server.gateway.internal.entity.DeviceHealth;
import com.intellermatrix.tasdeeq.server.gateway.internal.entity.DevicePairingTokenEntity;
import com.intellermatrix.tasdeeq.server.gateway.internal.entity.GatewayDeviceEntity;
import com.intellermatrix.tasdeeq.server.gateway.internal.repository.DevicePairingTokenRepository;
import com.intellermatrix.tasdeeq.server.gateway.internal.repository.GatewayDeviceRepository;
import com.intellermatrix.tasdeeq.server.shared.ErrorCode;
import com.intellermatrix.tasdeeq.server.shared.IdGenerator;
import com.intellermatrix.tasdeeq.server.shared.IdPrefix;
import com.intellermatrix.tasdeeq.server.shared.PhoneNumbers;
import com.intellermatrix.tasdeeq.server.shared.Sha256Hashing;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import org.hibernate.exception.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;

/**
 * Device pairing (spec §8.3, §9.1): a one-time admin-issued token exchanged for a long-lived
 * device credential, same random-then-hash shape {@code tenant}'s {@code ApiKeyService} already
 * established for API keys -- the raw secret is shown exactly once, only its hash is stored.
 */
@Service
public class PairingService {

    private static final Logger LOG = LoggerFactory.getLogger(PairingService.class);

    private static final SecureRandom RANDOM = new SecureRandom();

    // Named explicitly in V4__gateway.sql (not left to Postgres's implicit naming) so the two
    // unique constraints on gateway_device can be told apart here -- both throw the same
    // DataIntegrityViolationException, but they mean different things to the caller.
    private static final String GATEWAY_NUMBER_CONSTRAINT = "uq_gateway_device_gateway_number";

    private final DevicePairingTokenRepository pairingTokenRepository;
    private final GatewayDeviceRepository gatewayDeviceRepository;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public PairingService(
            DevicePairingTokenRepository pairingTokenRepository, GatewayDeviceRepository gatewayDeviceRepository,
            IdGenerator idGenerator, Clock clock) {
        this.pairingTokenRepository = pairingTokenRepository;
        this.gatewayDeviceRepository = gatewayDeviceRepository;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    @Transactional
    public CreatePairingTokenResponse createPairingToken(String label) {
        String token = randomSecret();
        String tokenHash = Sha256Hashing.sha256Hex(token);
        try {
            // saveAndFlush, not save: this method is @Transactional (unlike ApiKeyService's,
            // whose plain save() flushes immediately in its own mini-transaction), so a plain
            // save() only enqueues the INSERT -- it wouldn't actually hit Postgres, and so
            // couldn't throw, until commit time, which happens in the transactional proxy after
            // this method has already returned past this catch block entirely.
            pairingTokenRepository.saveAndFlush(new DevicePairingTokenEntity(tokenHash, label, clock.instant()));
        } catch (DataIntegrityViolationException e) {
            // Only one realistic cause reaches this: the partial unique index rejecting a second
            // still-pending token for a label already pending (token_hash colliding is a 256-bit
            // random value, as practically impossible as the ULID PK collisions ApiKeyService/
            // ClientAppService already accept the same risk on).
            throw labelTaken(label);
        }
        LOG.info("Issued a device pairing token for label '{}'", label);
        return new CreatePairingTokenResponse(token);
    }

    @Transactional
    public PairResponse pair(String rawToken, String gatewayNumber, String appVersion, String androidVersion) {
        String tokenHash = Sha256Hashing.sha256Hex(rawToken);
        DevicePairingTokenEntity pairingToken = pairingTokenRepository.findByTokenHashForUpdate(tokenHash)
                .filter(entity -> !entity.isUsed())
                .orElseThrow(PairingService::invalidToken);

        pairingToken.setUsedAt(clock.instant());
        pairingTokenRepository.save(pairingToken);

        String credential = randomSecret();
        String credentialHash = Sha256Hashing.sha256Hex(credential);
        String normalizedNumber = PhoneNumbers.normalize(gatewayNumber);
        GatewayDeviceEntity device = new GatewayDeviceEntity(
                idGenerator.newId(IdPrefix.DEVICE), pairingToken.getLabel(), normalizedNumber, credentialHash,
                appVersion, androidVersion, DeviceHealth.HEALTHY, clock.instant());
        try {
            // saveAndFlush for the same reason as createPairingToken above. The flush also
            // pushes the pending pairingToken.usedAt update (same persistence context) to
            // Postgres in the same round trip -- if this insert is rejected and we throw, the
            // enclosing @Transactional rolls back both, so the token isn't burned on a failed
            // pairing attempt.
            gatewayDeviceRepository.saveAndFlush(device);
        } catch (DataIntegrityViolationException e) {
            // Two distinct, real causes share this catch -- told apart by constraint name rather
            // than assuming either one, so a collision is never misreported as the other.
            if (violatesConstraint(e, GATEWAY_NUMBER_CONSTRAINT)) {
                throw gatewayNumberTaken(normalizedNumber);
            }
            // The token's own label was free among *pending* tokens (checked at issuance), but
            // an already-paired device can still hold this label permanently.
            throw labelTaken(pairingToken.getLabel());
        }

        LOG.info("Paired device {} ('{}') with gateway number {}",
                device.getId(), pairingToken.getLabel(), PhoneNumbers.mask(normalizedNumber));
        return new PairResponse(device.getId(), credential);
    }

    private static TsqApiException invalidToken() {
        LOG.warn("Rejected pairing attempt: unknown or already-used pairing token");
        return new TsqApiException(HttpStatus.NOT_FOUND, ErrorCode.PAIRING_TOKEN_INVALID, "Invalid pairing token");
    }

    private static TsqApiException labelTaken(String label) {
        LOG.warn("Rejected: device label '{}' is already pending or paired", label);
        return new TsqApiException(
                HttpStatus.CONFLICT, ErrorCode.DEVICE_LABEL_TAKEN,
                String.format("A device labeled '%s' is already pending or paired", label));
    }

    private static TsqApiException gatewayNumberTaken(String gatewayNumber) {
        LOG.warn("Rejected pairing attempt: gateway number {} is already registered to another device",
                PhoneNumbers.mask(gatewayNumber));
        return new TsqApiException(
                HttpStatus.CONFLICT, ErrorCode.GATEWAY_NUMBER_TAKEN,
                "This gateway number is already registered to another device");
    }

    private static boolean violatesConstraint(DataIntegrityViolationException e, String constraintName) {
        return e.getCause() instanceof ConstraintViolationException cve
                && constraintName.equals(cve.getConstraintName());
    }

    private String randomSecret() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
