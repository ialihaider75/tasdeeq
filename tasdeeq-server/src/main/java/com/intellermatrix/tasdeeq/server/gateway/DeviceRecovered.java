package com.intellermatrix.tasdeeq.server.gateway;

import java.time.Instant;

/** Published when a device's heartbeat arrives while it was {@code UNHEALTHY} (spec §9.3). */
public record DeviceRecovered(String deviceId, Instant occurredAt) {
}
