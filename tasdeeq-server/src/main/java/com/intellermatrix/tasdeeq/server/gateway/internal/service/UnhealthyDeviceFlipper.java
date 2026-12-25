package com.intellermatrix.tasdeeq.server.gateway.internal.service;

import com.intellermatrix.tasdeeq.server.gateway.DeviceUnhealthy;
import com.intellermatrix.tasdeeq.server.gateway.internal.repository.GatewayDeviceRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;

/**
 * Flips one device, in its own transaction, separate from {@code HeartbeatService
 * #sweepUnhealthyDevices}'s loop over every due row -- same split as {@code verification}'s
 * {@code PendingVerificationExpirer}, so one row failing never rolls back any other row the same
 * sweep tick already committed. The flip itself is one atomic conditional {@code UPDATE}
 * ({@link GatewayDeviceRepository#markUnhealthyIfStillStale}), not a read-then-write -- no
 * pessimistic/optimistic locking needed, since the row is only ever flipped by one statement
 * whose own {@code WHERE} clause re-checks both conditions against the latest committed row.
 */
@Service
public class UnhealthyDeviceFlipper {

    private final GatewayDeviceRepository gatewayDeviceRepository;
    private final ApplicationEventPublisher eventPublisher;

    UnhealthyDeviceFlipper(GatewayDeviceRepository gatewayDeviceRepository, ApplicationEventPublisher eventPublisher) {
        this.gatewayDeviceRepository = gatewayDeviceRepository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    boolean flipIfStillHealthy(String deviceId, Instant now, Instant cutoff) {
        if (gatewayDeviceRepository.markUnhealthyIfStillStale(deviceId, cutoff) == 0) {
            return false;
        }
        eventPublisher.publishEvent(new DeviceUnhealthy(deviceId, now));
        return true;
    }
}
