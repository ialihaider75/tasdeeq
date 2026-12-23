package com.intellermatrix.tasdeeq.server.gateway.internal.repository;

import com.intellermatrix.tasdeeq.server.gateway.internal.entity.DevicePairingTokenEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DevicePairingTokenRepository extends JpaRepository<DevicePairingTokenEntity, String> {
}
