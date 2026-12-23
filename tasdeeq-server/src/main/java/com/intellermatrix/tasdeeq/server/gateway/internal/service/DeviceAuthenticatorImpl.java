package com.intellermatrix.tasdeeq.server.gateway.internal.service;

import com.intellermatrix.tasdeeq.server.gateway.DeviceAuthenticator;
import com.intellermatrix.tasdeeq.server.gateway.ResolvedDevice;
import com.intellermatrix.tasdeeq.server.gateway.internal.entity.GatewayDeviceEntity;
import com.intellermatrix.tasdeeq.server.gateway.internal.repository.GatewayDeviceRepository;
import com.intellermatrix.tasdeeq.server.shared.ErrorCode;
import com.intellermatrix.tasdeeq.server.shared.Sha256Hashing;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * Resolves {@code Authorization: Device <credential>} on {@code /gateway/v1/**} to a {@link
 * ResolvedDevice}. Mirrors {@code tenant.internal.security.ClientAppAuthenticatorImpl}'s shape.
 */
@Component
class DeviceAuthenticatorImpl implements DeviceAuthenticator {

    private static final Logger LOG = LoggerFactory.getLogger(DeviceAuthenticatorImpl.class);

    private static final String PREFIX = "Device ";

    private final GatewayDeviceRepository gatewayDeviceRepository;

    DeviceAuthenticatorImpl(GatewayDeviceRepository gatewayDeviceRepository) {
        this.gatewayDeviceRepository = gatewayDeviceRepository;
    }

    @Override
    public ResolvedDevice authenticate(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith(PREFIX)) {
            throw rejected("missing or malformed Authorization header");
        }
        String credential = authorizationHeader.substring(PREFIX.length());
        String hash = Sha256Hashing.sha256Hex(credential);

        GatewayDeviceEntity device = find(hash).filter(d -> !d.isRevoked())
                .orElseThrow(() -> rejected("unknown or revoked device credential"));

        LOG.debug("Resolved device {}", device.getId());
        return new ResolvedDevice(device.getId(), device.getGatewayNumber());
    }

    private Optional<GatewayDeviceEntity> find(String hash) {
        return gatewayDeviceRepository.findByCredentialHash(hash);
    }

    private static TsqApiException rejected(String reason) {
        LOG.warn("Rejected device authentication: {}", reason);
        return new TsqApiException(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED, "Invalid device credential");
    }
}
