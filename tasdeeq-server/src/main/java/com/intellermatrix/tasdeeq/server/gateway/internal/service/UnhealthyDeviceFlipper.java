package com.intellermatrix.tasdeeq.server.gateway.internal.service;

import com.intellermatrix.tasdeeq.server.gateway.DeviceUnhealthy;
import com.intellermatrix.tasdeeq.server.gateway.internal.entity.DeviceHealth;
import com.intellermatrix.tasdeeq.server.gateway.internal.entity.GatewayDeviceEntity;
import com.intellermatrix.tasdeeq.server.gateway.internal.repository.GatewayDeviceRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;

/**
 * Flips one device, in its own transaction, separate from {@code HeartbeatService
 * #sweepUnhealthyDevices}'s loop over every due row -- same split as {@code verification}'s
 * {@code PendingVerificationExpirer}, so one row failing never rolls back any other row the same
 * sweep tick already committed. Re-checks {@code HEALTHY} itself: a heartbeat can recover this
 * exact device between the orchestrator's query and this call actually running.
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
    boolean flipIfStillHealthy(String deviceId, Instant now) {
        Optional<GatewayDeviceEntity> maybeDevice = gatewayDeviceRepository.findById(deviceId);
        if (maybeDevice.isEmpty() || maybeDevice.get().getHealth() != DeviceHealth.HEALTHY) {
            return false;
        }
        GatewayDeviceEntity device = maybeDevice.get();
        device.setHealth(DeviceHealth.UNHEALTHY);
        gatewayDeviceRepository.save(device);
        eventPublisher.publishEvent(new DeviceUnhealthy(deviceId, now));
        return true;
    }
}
