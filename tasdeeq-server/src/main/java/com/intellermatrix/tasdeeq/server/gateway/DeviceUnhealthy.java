package com.intellermatrix.tasdeeq.server.gateway;

import java.time.Instant;

/** Published when {@code UnhealthyDeviceSweep} flips a device past its missed-heartbeat threshold
 * (FR-13: 3 missed beats). */
public record DeviceUnhealthy(String deviceId, Instant occurredAt) {
}
