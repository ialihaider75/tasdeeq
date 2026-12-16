package com.intellermatrix.tasdeeq.server.verification.internal.repository;

import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationEntity;
import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface VerificationRepository extends JpaRepository<VerificationEntity, String> {

    List<VerificationEntity> findByStatusAndExpiresAtBefore(VerificationStatus status, Instant now);

    List<VerificationEntity> findByStatus(VerificationStatus status);
}
