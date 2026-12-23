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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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
        pairingTokenRepository.save(new DevicePairingTokenEntity(tokenHash, label, clock.instant()));
        LOG.info("Issued a device pairing token for label '{}'", label);
        return new CreatePairingTokenResponse(token);
    }

    @Transactional
    public PairResponse pair(String rawToken, String gatewayNumber, String appVersion, String androidVersion) {
        String tokenHash = Sha256Hashing.sha256Hex(rawToken);
        DevicePairingTokenEntity pairingToken = pairingTokenRepository.findById(tokenHash)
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
        gatewayDeviceRepository.save(device);

        LOG.info("Paired device {} ('{}') with gateway number {}",
                device.getId(), pairingToken.getLabel(), PhoneNumbers.mask(normalizedNumber));
        return new PairResponse(device.getId(), credential);
    }

    private static TsqApiException invalidToken() {
        LOG.warn("Rejected pairing attempt: unknown or already-used pairing token");
        return new TsqApiException(HttpStatus.NOT_FOUND, ErrorCode.PAIRING_TOKEN_INVALID, "Invalid pairing token");
    }

    private String randomSecret() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
