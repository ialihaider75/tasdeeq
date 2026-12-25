package com.intellermatrix.tasdeeq.server.gateway.internal.service;

import com.intellermatrix.tasdeeq.server.gateway.DeviceRecovered;
import com.intellermatrix.tasdeeq.server.gateway.internal.config.GatewayProperties;
import com.intellermatrix.tasdeeq.server.gateway.internal.entity.DeviceHealth;
import com.intellermatrix.tasdeeq.server.gateway.internal.entity.GatewayDeviceEntity;
import com.intellermatrix.tasdeeq.server.gateway.internal.repository.GatewayDeviceRepository;
import com.intellermatrix.tasdeeq.server.shared.ErrorCode;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** FR-13: records a device's liveness beat and sweeps devices that have missed 3 of them.
 * Flips {@code UNHEALTHY -> HEALTHY} and publishes {@link DeviceRecovered} only on that exact
 * edge transition -- a routine beat from an already-{@code HEALTHY} device must never re-publish
 * it (spec §9.3). */
@Service
public class HeartbeatService {

    private static final Logger LOG = LoggerFactory.getLogger(HeartbeatService.class);

    private final GatewayDeviceRepository gatewayDeviceRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final GatewayProperties properties;
    private final UnhealthyDeviceFlipper unhealthyDeviceFlipper;
    private final Clock clock;

    public HeartbeatService(
            GatewayDeviceRepository gatewayDeviceRepository, ApplicationEventPublisher eventPublisher,
            GatewayProperties properties, UnhealthyDeviceFlipper unhealthyDeviceFlipper, Clock clock) {
        this.gatewayDeviceRepository = gatewayDeviceRepository;
        this.eventPublisher = eventPublisher;
        this.properties = properties;
        this.unhealthyDeviceFlipper = unhealthyDeviceFlipper;
        this.clock = clock;
    }

    @Transactional
    public Duration recordHeartbeat(
            String deviceId, String appVersion, Integer battery, String networkType, Integer signalLevel,
            Integer queueDepth) {
        // Not a reachable race today: DeviceCredentialAuthFilter/DeviceAuthenticatorImpl already
        // resolved this exact deviceId from the same credential moments earlier in this same
        // request, confirming the row exists. Nothing in this codebase deletes a gateway_device
        // row, so an empty Optional here would mean that invariant broke -- this just turns that
        // into the project's typed error shape instead of a raw NoSuchElementException/500. Note:
        // once device revocation exists, it won't surface here either -- revoked_at is a soft
        // revoke (the row stays, isRevoked() flips true), not a delete; this method doesn't check
        // isRevoked() at all yet, so a revoked device could currently still heartbeat and get
        // marked HEALTHY again. Add that check here when a revoke-device endpoint ships.
        GatewayDeviceEntity device = gatewayDeviceRepository.findById(deviceId).orElseThrow(HeartbeatService::unknownDevice);

        Instant now = clock.instant();
        boolean wasUnhealthy = device.getHealth() == DeviceHealth.UNHEALTHY;
        device.setHealth(DeviceHealth.HEALTHY);
        device.setLastHeartbeatAt(now);
        gatewayDeviceRepository.save(device);

        if (wasUnhealthy) {
            eventPublisher.publishEvent(new DeviceRecovered(deviceId, now));
            LOG.info("Device {} recovered", deviceId);
        } else {
            LOG.debug("Heartbeat from device {} (battery={}, network={}, signal={}, queueDepth={}, appVersion={})",
                    deviceId, battery, networkType, signalLevel, queueDepth, appVersion);
        }
        return properties.heartbeatInterval();
    }

    /** {@code UnhealthyDeviceSweep}'s one call. Finds due rows, then delegates one-row-per-
     * transaction to {@link UnhealthyDeviceFlipper} -- never one batch transaction, so one row's
     * failure can't roll back another row this same tick already committed (same split as
     * {@code verification}'s {@code ExpirySweep}/{@code PendingVerificationExpirer}). */
    public int sweepUnhealthyDevices(Instant now) {
        Instant cutoff = now.minus(properties.heartbeatInterval().multipliedBy(properties.missedBeatsThreshold()));
        List<GatewayDeviceEntity> dueDevices =
                gatewayDeviceRepository.findByHealthAndLastHeartbeatAtBefore(DeviceHealth.HEALTHY, cutoff);
        int flippedCount = 0;
        for (GatewayDeviceEntity dueDevice : dueDevices) {
            if (unhealthyDeviceFlipper.flipIfStillHealthy(dueDevice.getId(), now)) {
                flippedCount++;
            }
        }
        if (flippedCount == 0) {
            LOG.debug("No devices past the missed-heartbeat threshold");
        } else {
            LOG.info("Flipped {} device(s) to UNHEALTHY", flippedCount);
        }
        return flippedCount;
    }

    private static TsqApiException unknownDevice() {
        LOG.warn("Rejected heartbeat: deviceId resolved by auth no longer exists");
        return new TsqApiException(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED, "Invalid device credential");
    }
}
