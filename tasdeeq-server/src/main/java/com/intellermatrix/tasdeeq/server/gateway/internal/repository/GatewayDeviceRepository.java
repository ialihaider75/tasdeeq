package com.intellermatrix.tasdeeq.server.gateway.internal.repository;

import com.intellermatrix.tasdeeq.server.gateway.internal.entity.DeviceHealth;
import com.intellermatrix.tasdeeq.server.gateway.internal.entity.GatewayDeviceEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface GatewayDeviceRepository extends JpaRepository<GatewayDeviceEntity, String> {

    Optional<GatewayDeviceEntity> findByCredentialHash(String credentialHash);

    List<GatewayDeviceEntity> findByHealthAndLastHeartbeatAtBefore(DeviceHealth health, Instant cutoff);

    /**
     * Atomic: bumps {@code last_heartbeat_at} only if the row is still {@code HEALTHY} at update
     * time -- the common heartbeat case, and no-op (returns 0) if the device is {@code
     * UNHEALTHY} (try {@link #recoverAndTouchHeartbeat} next) or doesn't exist.
     */
    @Modifying
    @Query("update GatewayDeviceEntity g set g.lastHeartbeatAt = :now "
            + "where g.id = :id and g.health = com.intellermatrix.tasdeeq.server.gateway.internal.entity.DeviceHealth.HEALTHY")
    int touchHeartbeatIfHealthy(@Param("id") String id, @Param("now") Instant now);

    /**
     * Atomic: flips {@code UNHEALTHY -> HEALTHY} and bumps {@code last_heartbeat_at} in one
     * statement, only if the row is still {@code UNHEALTHY} at update time. Returns 0 if it's
     * already {@code HEALTHY} (recovered by a concurrent heartbeat, or never unhealthy) or
     * doesn't exist.
     */
    @Modifying
    @Query("update GatewayDeviceEntity g set g.health = com.intellermatrix.tasdeeq.server.gateway.internal.entity.DeviceHealth.HEALTHY, "
            + "g.lastHeartbeatAt = :now "
            + "where g.id = :id and g.health = com.intellermatrix.tasdeeq.server.gateway.internal.entity.DeviceHealth.UNHEALTHY")
    int recoverAndTouchHeartbeat(@Param("id") String id, @Param("now") Instant now);

    /**
     * Atomic: flips {@code HEALTHY -> UNHEALTHY} only if the row is still {@code HEALTHY} *and*
     * still past {@code cutoff} at update time -- the single statement that closes the
     * heartbeat-vs-sweep race. A heartbeat that commits between the sweep's own {@link
     * #findByHealthAndLastHeartbeatAtBefore} read and this call refreshes {@code
     * last_heartbeat_at}, so this {@code WHERE} clause naturally excludes the row: Postgres
     * evaluates it against the latest committed row when this statement takes the row's write
     * lock, not against whatever the sweep read earlier. No locking needed on either side.
     */
    @Modifying
    @Query("update GatewayDeviceEntity g set g.health = com.intellermatrix.tasdeeq.server.gateway.internal.entity.DeviceHealth.UNHEALTHY "
            + "where g.id = :id and g.health = com.intellermatrix.tasdeeq.server.gateway.internal.entity.DeviceHealth.HEALTHY "
            + "and g.lastHeartbeatAt < :cutoff")
    int markUnhealthyIfStillStale(@Param("id") String id, @Param("cutoff") Instant cutoff);
}
