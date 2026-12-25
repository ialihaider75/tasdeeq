package com.intellermatrix.tasdeeq.server.gateway.internal.repository;

import com.intellermatrix.tasdeeq.server.gateway.internal.entity.DeviceHealth;
import com.intellermatrix.tasdeeq.server.gateway.internal.entity.GatewayDeviceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface GatewayDeviceRepository extends JpaRepository<GatewayDeviceEntity, String> {

    Optional<GatewayDeviceEntity> findByCredentialHash(String credentialHash);

    List<GatewayDeviceEntity> findByHealthAndLastHeartbeatAtBefore(DeviceHealth health, Instant cutoff);
}
