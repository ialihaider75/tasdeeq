package com.intellermatrix.tasdeeq.server.tenant.internal.repository;

import com.intellermatrix.tasdeeq.server.tenant.internal.entity.ClientAppEntity;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ClientAppRepository extends JpaRepository<ClientAppEntity, String> {
}
