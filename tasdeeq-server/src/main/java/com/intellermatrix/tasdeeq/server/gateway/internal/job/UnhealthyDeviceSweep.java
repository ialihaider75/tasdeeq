package com.intellermatrix.tasdeeq.server.gateway.internal.job;

import com.intellermatrix.tasdeeq.server.gateway.internal.service.HeartbeatService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;

/** Closes FR-13: a device missing 3 heartbeats in a row goes {@code UNHEALTHY} on its own, with no
 * external trigger. Interval configurable via {@code tasdeeq.gateway.unhealthy-sweep-interval}
 * (default {@code PT30S}) -- separate from {@code tasdeeq.gateway.heartbeat-interval}, which sets
 * the missed-beat threshold itself, not how often this job polls for it. */
@Component
class UnhealthyDeviceSweep {

    private final HeartbeatService heartbeatService;
    private final Clock clock;

    UnhealthyDeviceSweep(HeartbeatService heartbeatService, Clock clock) {
        this.heartbeatService = heartbeatService;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${tasdeeq.gateway.unhealthy-sweep-interval:PT30S}")
    void sweep() {
        heartbeatService.sweepUnhealthyDevices(clock.instant());
    }
}
