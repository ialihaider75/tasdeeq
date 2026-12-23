package com.intellermatrix.tasdeeq.server.gateway;

/** The {@code /gateway/v1/**} request principal, set by {@code DeviceCredentialAuthFilter}. */
public record ResolvedDevice(String deviceId, String gatewayNumber) {
}
