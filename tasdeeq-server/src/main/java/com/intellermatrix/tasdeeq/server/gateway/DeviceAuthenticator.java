package com.intellermatrix.tasdeeq.server.gateway;

/**
 * Resolves the {@code Authorization: Device <credential>} header on {@code /gateway/v1/**} to a
 * {@link ResolvedDevice}. Mirrors {@code tenant.ClientAppAuthenticator}'s shape exactly.
 */
public interface DeviceAuthenticator {

    ResolvedDevice authenticate(String authorizationHeader);
}
