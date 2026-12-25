package com.intellermatrix.tasdeeq.server.gateway.internal.service;

import com.intellermatrix.tasdeeq.server.gateway.DeviceRecovered;
import com.intellermatrix.tasdeeq.server.gateway.internal.config.GatewayProperties;
import com.intellermatrix.tasdeeq.server.gateway.internal.entity.DeviceHealth;
import com.intellermatrix.tasdeeq.server.gateway.internal.repository.GatewayDeviceRepository;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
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
    void FR13_healthyDeviceHeartbeatTouchesTheTimestampAloneAndPublishesNothing() {
        when(repository.touchHeartbeatIfHealthy("dev_1", NOW)).thenReturn(1);

        Duration interval = service.recordHeartbeat("dev_1", "1.2.0", 80, "LTE", 3, 0);

        assertThat(interval).isEqualTo(Duration.ofSeconds(60));
        verify(repository, never()).recoverAndTouchHeartbeat(any(), any());
        verify(publisher, never()).publishEvent(any());
    }

    @Test
    void FR13_unhealthyDeviceHeartbeatFlipsToHealthyAndPublishesDeviceRecoveredExactlyOnce() {
        when(repository.touchHeartbeatIfHealthy("dev_2", NOW)).thenReturn(0);
        when(repository.recoverAndTouchHeartbeat("dev_2", NOW)).thenReturn(1);

        service.recordHeartbeat("dev_2", "1.2.0", 80, "LTE", 3, 0);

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
        when(repository.touchHeartbeatIfHealthy("dev_missing", NOW)).thenReturn(0);
        when(repository.recoverAndTouchHeartbeat("dev_missing", NOW)).thenReturn(0);

        assertThatThrownBy(() -> service.recordHeartbeat("dev_missing", "1.2.0", 80, "LTE", 3, 0))
                .isInstanceOf(TsqApiException.class);
        verifyNoMoreInteractions(publisher);
    }
}
