package com.intellermatrix.tasdeeq.server.tenant.internal.dto;

import com.intellermatrix.tasdeeq.server.tenant.internal.entity.ClientAppEntity;

import java.time.Instant;

public record ClientAppResponse(String id, String name, String displayName, String status, Instant createdAt) {

    public static ClientAppResponse from(ClientAppEntity entity) {
        return new ClientAppResponse(
                entity.getId(), entity.getName(), entity.getDisplayName(),
                entity.getStatus().name(), entity.getCreatedAt());
    }
}
