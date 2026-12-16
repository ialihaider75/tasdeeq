package com.intellermatrix.tasdeeq.server.verification.internal.repository;

import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationEntity;
import com.intellermatrix.tasdeeq.server.verification.internal.entity.VerificationEventEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VerificationEventRepository extends JpaRepository<VerificationEventEntity, String> {

    int countByVerification(VerificationEntity verification);
}
