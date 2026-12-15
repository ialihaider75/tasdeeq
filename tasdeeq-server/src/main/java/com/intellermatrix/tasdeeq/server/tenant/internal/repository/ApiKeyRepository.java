package com.intellermatrix.tasdeeq.server.tenant.internal.repository;

import com.intellermatrix.tasdeeq.server.tenant.internal.entity.ApiKeyEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ApiKeyRepository extends JpaRepository<ApiKeyEntity, String> {

    Optional<ApiKeyEntity> findByHash(String hash);
}
