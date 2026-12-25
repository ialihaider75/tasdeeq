package com.intellermatrix.tasdeeq.server.gateway.internal.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/** All {@code tasdeeq.gateway.*} settings. {@code heartbeatInterval} is echoed back in every
 * heartbeat response so the real Android app never needs its own hardcoded value (spec §9.3); a
 * device is considered unhealthy once it has missed {@code missedBeatsThreshold} of these (FR-13
 * default: 3), independent of {@code unhealthySweepInterval}, which is only how often {@code
 * UnhealthyDeviceSweep} polls for devices past that threshold. */
@ConfigurationProperties(prefix = "tasdeeq.gateway")
public record GatewayProperties(Duration heartbeatInterval, Duration unhealthySweepInterval, int missedBeatsThreshold) {
}
