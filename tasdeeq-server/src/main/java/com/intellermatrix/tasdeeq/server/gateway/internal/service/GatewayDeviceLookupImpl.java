package com.intellermatrix.tasdeeq.server.gateway.internal.service;

import com.intellermatrix.tasdeeq.server.gateway.GatewayDeviceLookup;
import com.intellermatrix.tasdeeq.server.gateway.internal.entity.GatewayDeviceEntity;
import com.intellermatrix.tasdeeq.server.gateway.internal.repository.GatewayDeviceRepository;
import org.springframework.stereotype.Component;

import java.util.Optional;

@Component
class GatewayDeviceLookupImpl implements GatewayDeviceLookup {

    private final GatewayDeviceRepository gatewayDeviceRepository;

    GatewayDeviceLookupImpl(GatewayDeviceRepository gatewayDeviceRepository) {
        this.gatewayDeviceRepository = gatewayDeviceRepository;
    }

    @Override
    public Optional<String> gatewayNumberOf(String deviceId) {
        return gatewayDeviceRepository.findById(deviceId).map(GatewayDeviceEntity::getGatewayNumber);
    }
}
