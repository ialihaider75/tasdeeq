package com.intellermatrix.tasdeeq.server.gateway.internal.dto;

import jakarta.validation.constraints.Size;

/** None of these fields are persisted (spec/M2-design.md: a heartbeat only updates {@code
 * last_heartbeat_at} and, on the {@code UNHEALTHY -> HEALTHY} edge, {@code health}) -- they exist
 * for parity with the real Android app's payload (spec §9.2) and future alerting consumers. */
public record HeartbeatRequest(
        @Size(max = 50) String appVersion, Integer battery, String networkType, Integer signalLevel,
        Integer queueDepth) {
}
