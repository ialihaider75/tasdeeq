package com.intellermatrix.tasdeeq.server.gateway.internal.repository;

import com.intellermatrix.tasdeeq.server.gateway.internal.entity.GatewayDeviceEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface GatewayDeviceRepository extends JpaRepository<GatewayDeviceEntity, String> {

    Optional<GatewayDeviceEntity> findByCredentialHash(String credentialHash);
}
