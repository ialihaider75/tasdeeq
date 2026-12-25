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
        Instant now = clock.instant();
        if (touchHeartbeatAndReportWhetherRecovered(deviceId, now)) {
            eventPublisher.publishEvent(new DeviceRecovered(deviceId, now));
            LOG.info("Device {} recovered", deviceId);
        } else {
            LOG.debug("Heartbeat from device {} (battery={}, network={}, signal={}, queueDepth={}, appVersion={})",
                    deviceId, battery, networkType, signalLevel, queueDepth, appVersion);
        }
        return properties.heartbeatInterval();
    }

    /**
     * The common case (already {@code HEALTHY}) is one atomic conditional UPDATE -- no locking,
     * since {@code touchHeartbeatIfHealthy}'s own {@code WHERE} clause is re-checked against the
     * latest committed row. That statement can't match a currently-{@code UNHEALTHY} row, so the
     * rarer recovery case falls back to a locked read-then-write ({@link
     * GatewayDeviceRepository#findByIdForUpdate}): two concurrent heartbeats recovering the same
     * device (e.g. a client retry overlapping the original request) must serialize on that lock,
     * not race two independent conditional UPDATEs -- an earlier version of this method tried
     * exactly that and let the race's loser fall through to a spurious "unknown device" 401
     * (found by independent review, reproduced in {@code
     * HeartbeatServiceIT#FR13_concurrentHeartbeatsRecoveringTheSameDeviceNeverThrowAndRecoverExactlyOnce}).
     * Returns whether this call recovered the device.
     *
     * <p>An empty {@link GatewayDeviceRepository#findByIdForUpdate} is not a reachable "unknown
     * device" case today via the normal flow: {@code DeviceCredentialAuthFilter}/{@code
     * DeviceAuthenticatorImpl} already resolved this exact {@code deviceId} from the same
     * credential moments earlier in this same request, and nothing in this codebase deletes a
     * {@code gateway_device} row. This only turns that "should never happen" case into the
     * project's typed error shape instead of a raw 500. Note: once device revocation exists, it
     * won't surface here either -- {@code revoked_at} is a soft revoke (the row stays, {@code
     * isRevoked()} flips true, health is untouched), so a revoked device would still heartbeat
     * successfully. Add an {@code isRevoked()} check here when a revoke-device endpoint ships.
     */
    private boolean touchHeartbeatAndReportWhetherRecovered(String deviceId, Instant now) {
        if (gatewayDeviceRepository.touchHeartbeatIfHealthy(deviceId, now) == 1) {
            return false;
        }
        GatewayDeviceEntity device =
                gatewayDeviceRepository.findByIdForUpdate(deviceId).orElseThrow(HeartbeatService::unknownDevice);
        boolean wasUnhealthy = device.getHealth() == DeviceHealth.UNHEALTHY;
        device.setHealth(DeviceHealth.HEALTHY);
        device.setLastHeartbeatAt(now);
        gatewayDeviceRepository.save(device);
        return wasUnhealthy;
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
            if (unhealthyDeviceFlipper.flipIfStillHealthy(dueDevice.getId(), now, cutoff)) {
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
