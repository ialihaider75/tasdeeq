package com.intellermatrix.tasdeeq.server.gateway.internal.dto;

import java.time.Duration;

/** Echoes the configured heartbeat interval (spec §9.3) so the real Android app never needs its
 * own hardcoded value. */
public record HeartbeatResponse(Duration heartbeatInterval) {
}
