package com.intellermatrix.tasdeeq.server.tenant.internal.dto;

/** The only response that ever shows the raw key — never shown again after this. */
public record CreateApiKeyResponse(String id, String key, String prefix) {
}
