package com.intellermatrix.tasdeeq.server.gateway.internal.repository;

import com.intellermatrix.tasdeeq.server.gateway.internal.entity.DeviceHealth;
import com.intellermatrix.tasdeeq.server.gateway.internal.entity.GatewayDeviceEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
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
     * UNHEALTHY} (fall back to {@link #findByIdForUpdate}) or doesn't exist.
     */
    @Modifying
    @Query("update GatewayDeviceEntity g set g.lastHeartbeatAt = :now "
            + "where g.id = :id and g.health = com.intellermatrix.tasdeeq.server.gateway.internal.entity.DeviceHealth.HEALTHY")
    int touchHeartbeatIfHealthy(@Param("id") String id, @Param("now") Instant now);

    /**
     * Row-locking read used by {@code HeartbeatService}'s recovery path -- only reached once
     * {@link #touchHeartbeatIfHealthy} has already ruled out the common already-{@code HEALTHY}
     * case, so this is the rare path, not the hot one. A plain read-then-write isn't enough here:
     * two concurrent heartbeats for the same currently-{@code UNHEALTHY} device (e.g. a client
     * retry overlapping the original request) would otherwise both decide "recover it" from their
     * own stale read, and whichever loses would try to flip a row that's already {@code HEALTHY}
     * by the time its write lands -- indistinguishable, without the lock, from the device never
     * having existed. Same shape as {@code VerificationRepository#findByIdForUpdate}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select g from GatewayDeviceEntity g where g.id = :id")
    Optional<GatewayDeviceEntity> findByIdForUpdate(@Param("id") String id);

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
