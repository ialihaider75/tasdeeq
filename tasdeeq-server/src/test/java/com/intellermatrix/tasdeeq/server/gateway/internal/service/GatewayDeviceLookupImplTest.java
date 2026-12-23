package com.intellermatrix.tasdeeq.server.gateway.internal.service;

import com.intellermatrix.tasdeeq.server.gateway.internal.entity.DeviceHealth;
import com.intellermatrix.tasdeeq.server.gateway.internal.entity.GatewayDeviceEntity;
import com.intellermatrix.tasdeeq.server.gateway.internal.repository.GatewayDeviceRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GatewayDeviceLookupImplTest {

    @Mock
    private GatewayDeviceRepository gatewayDeviceRepository;

    @Test
    void returnsTheGatewayNumberForAKnownDevice() {
        GatewayDeviceEntity device = new GatewayDeviceEntity(
                "dev_1", "pixel-1", "+923211234567", "hash", null, null, DeviceHealth.HEALTHY, Instant.now());
        when(gatewayDeviceRepository.findById("dev_1")).thenReturn(Optional.of(device));
        GatewayDeviceLookupImpl lookup = new GatewayDeviceLookupImpl(gatewayDeviceRepository);

        assertThat(lookup.gatewayNumberOf("dev_1")).contains("+923211234567");
    }

    @Test
    void returnsEmptyForAnUnknownDevice() {
        when(gatewayDeviceRepository.findById("missing")).thenReturn(Optional.empty());
        GatewayDeviceLookupImpl lookup = new GatewayDeviceLookupImpl(gatewayDeviceRepository);

        assertThat(lookup.gatewayNumberOf("missing")).isEmpty();
    }
}
