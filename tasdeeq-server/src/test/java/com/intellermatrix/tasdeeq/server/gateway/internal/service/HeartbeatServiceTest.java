package com.intellermatrix.tasdeeq.server.gateway.internal.service;

import com.intellermatrix.tasdeeq.server.gateway.DeviceRecovered;
import com.intellermatrix.tasdeeq.server.gateway.internal.config.GatewayProperties;
import com.intellermatrix.tasdeeq.server.gateway.internal.entity.DeviceHealth;
import com.intellermatrix.tasdeeq.server.gateway.internal.entity.GatewayDeviceEntity;
import com.intellermatrix.tasdeeq.server.gateway.internal.repository.GatewayDeviceRepository;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class HeartbeatServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-25T10:00:00Z");
    private static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);
    private static final GatewayProperties PROPERTIES =
            new GatewayProperties(Duration.ofSeconds(60), Duration.ofSeconds(30), 3);

    private final GatewayDeviceRepository repository = mock(GatewayDeviceRepository.class);
    private final ApplicationEventPublisher publisher = mock(ApplicationEventPublisher.class);
    private final UnhealthyDeviceFlipper unhealthyDeviceFlipper = mock(UnhealthyDeviceFlipper.class);
    private final HeartbeatService service =
            new HeartbeatService(repository, publisher, PROPERTIES, unhealthyDeviceFlipper, CLOCK);

    @Test
    void FR13_healthyDeviceHeartbeatUpdatesLastHeartbeatAtAndPublishesNothing() {
        GatewayDeviceEntity device = healthyDevice();
        when(repository.findById("dev_1")).thenReturn(Optional.of(device));

        Duration interval = service.recordHeartbeat("dev_1", "1.2.0", 80, "LTE", 3, 0);

        assertThat(device.getLastHeartbeatAt()).isEqualTo(NOW);
        assertThat(device.getHealth()).isEqualTo(DeviceHealth.HEALTHY);
        assertThat(interval).isEqualTo(Duration.ofSeconds(60));
        verify(publisher, never()).publishEvent(any());
    }

    @Test
    void FR13_unhealthyDeviceHeartbeatFlipsToHealthyAndPublishesDeviceRecoveredExactlyOnce() {
        GatewayDeviceEntity device = unhealthyDevice();
        when(repository.findById("dev_2")).thenReturn(Optional.of(device));

        service.recordHeartbeat("dev_2", "1.2.0", 80, "LTE", 3, 0);

        assertThat(device.getHealth()).isEqualTo(DeviceHealth.HEALTHY);
        assertThat(device.getLastHeartbeatAt()).isEqualTo(NOW);
        verify(publisher).publishEvent(new DeviceRecovered("dev_2", NOW));
    }

    @Test
    void FR13_sweepUsesTheConfiguredMissedBeatsThresholdNotAHardcodedOne() {
        GatewayProperties customThreshold = new GatewayProperties(Duration.ofSeconds(60), Duration.ofSeconds(30), 5);
        HeartbeatService serviceWithCustomThreshold =
                new HeartbeatService(repository, publisher, customThreshold, unhealthyDeviceFlipper, CLOCK);
        when(repository.findByHealthAndLastHeartbeatAtBefore(any(), any())).thenReturn(List.of());

        serviceWithCustomThreshold.sweepUnhealthyDevices(NOW);

        // 5 missed beats x 60s interval = 300s, not the FR-13 default of 3 x 60s = 180s.
        verify(repository).findByHealthAndLastHeartbeatAtBefore(eq(DeviceHealth.HEALTHY), eq(NOW.minusSeconds(300)));
    }

    @Test
    void FR13_unknownDeviceIdThrows() {
        when(repository.findById("dev_missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.recordHeartbeat("dev_missing", "1.2.0", 80, "LTE", 3, 0))
                .isInstanceOf(TsqApiException.class);
    }

    private static GatewayDeviceEntity healthyDevice() {
        return new GatewayDeviceEntity(
                "dev_1", "pixel-1", "+923211234567", "hash-1", "1.1.0", "14", DeviceHealth.HEALTHY, NOW);
    }

    private static GatewayDeviceEntity unhealthyDevice() {
        return new GatewayDeviceEntity(
                "dev_2", "pixel-2", "+923211234568", "hash-2", "1.1.0", "14", DeviceHealth.UNHEALTHY, NOW);
    }
}
