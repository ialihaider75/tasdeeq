package com.intellermatrix.tasdeeq.server.gateway.internal.repository;

import com.intellermatrix.tasdeeq.server.gateway.internal.entity.DevicePairingTokenEntity;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface DevicePairingTokenRepository extends JpaRepository<DevicePairingTokenEntity, String> {

    /**
     * Row-locking read for redeeming a token -- {@code PairingService.pair} must use this, not
     * {@code findById}. Two callers presenting the same raw token (a client retry, or someone
     * racing a captured token) otherwise both read {@code used_at IS NULL} before either commits,
     * and both redeem it. This forces the second caller to block until the first's transaction
     * commits (or rolls back), then re-read the now-committed {@code used_at} and correctly see
     * the token as already spent -- same shape as {@code VerificationRepository.findByIdForUpdate}.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from DevicePairingTokenEntity t where t.tokenHash = :tokenHash")
    Optional<DevicePairingTokenEntity> findByTokenHashForUpdate(@Param("tokenHash") String tokenHash);
}
