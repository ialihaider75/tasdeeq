package com.intellermatrix.tasdeeq.server.gateway.internal.service;

import com.intellermatrix.tasdeeq.server.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Calls {@link HeartbeatService#sweepUnhealthyDevices} directly against a real Postgres row and
 * asserts on its returned count -- same shape as {@code VerificationServiceIT
 * #FR7_expirePastDueFlipsOnlyRowsPastTheGivenInstant} asserting on {@code
 * VerificationService#expirePastDue}'s return value. {@code UnhealthyDeviceSweepIT} already
 * proves the real {@code @Scheduled} trigger end-to-end; this proves the orchestrator's own count
 * is correct, independent of the scheduler.
 */
class HeartbeatServiceIT extends IntegrationTestSupport {

    @Autowired
    private HeartbeatService heartbeatService;

    @Test
    void FR13_sweepUnhealthyDevicesReturnsTheCountOfDevicesItActuallyFlipped() {
        String staleDeviceId = "dev_sweep_count_stale_it";
        String recentDeviceId = "dev_sweep_count_recent_it";
        Instant now = Instant.now();
        dbOperations.insertHealthyDevice(staleDeviceId, "+923211112225", now.minus(Duration.ofHours(1)));
        dbOperations.insertHealthyDevice(recentDeviceId, "+923211112226", now);

        int flippedCount = heartbeatService.sweepUnhealthyDevices(now);

        assertThat(flippedCount).isEqualTo(1);
        assertThat(dbOperations.deviceHealth(staleDeviceId)).isEqualTo("UNHEALTHY");
        assertThat(dbOperations.deviceHealth(recentDeviceId)).isEqualTo("HEALTHY");
    }
}
