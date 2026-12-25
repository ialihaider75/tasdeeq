package com.intellermatrix.tasdeeq.server.gateway.internal.job;

import com.intellermatrix.tasdeeq.server.gateway.DeviceUnhealthy;
import com.intellermatrix.tasdeeq.server.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;
import org.springframework.test.context.TestPropertySource;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

/**
 * Proves the real {@code @Scheduled} sweep end-to-end: a stale {@code HEALTHY} device flips to
 * {@code UNHEALTHY} and publishes {@code DeviceUnhealthy} exactly once, while a recently-beating
 * device is left alone -- same shape as {@code verification.internal.job.ExpirySweepIT}, shrinking
 * the configured intervals so the test doesn't wait on the real 60s/30s production defaults.
 *
 * <p>Events are captured via a dedicated {@link EventCapture} bean, not Spring Test's {@code
 * ApplicationEvents} -- that extension only records events published on the test's own thread,
 * and {@code UnhealthyDeviceSweep} runs on a separate {@code scheduling-1} thread, confirmed by
 * running this test and seeing the recorder stay empty despite the flip actually happening.
 */
@TestPropertySource(properties = {
        "tasdeeq.gateway.heartbeat-interval=PT1S",
        "tasdeeq.gateway.unhealthy-sweep-interval=PT1S"
})
@Import(UnhealthyDeviceSweepIT.EventCaptureConfig.class)
class UnhealthyDeviceSweepIT extends IntegrationTestSupport {

    @Autowired
    private EventCapture eventCapture;

    @Test
    void FR13_aStaleHealthyDeviceFlipsToUnhealthyAndPublishesDeviceUnhealthyExactlyOnceWhileARecentOneStaysHealthy() {
        String staleDeviceId = "dev_sweep_stale_it";
        String recentDeviceId = "dev_sweep_recent_it";
        Instant now = Instant.now();
        // 3x the 1s heartbeat interval is 3s -- 10s is comfortably past that.
        dbOperations.insertHealthyDevice(staleDeviceId, "+923211112222", now.minus(Duration.ofSeconds(10)));
        dbOperations.insertHealthyDevice(recentDeviceId, "+923211112223", now);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(dbOperations.deviceHealth(staleDeviceId)).isEqualTo("UNHEALTHY"));

        assertThat(dbOperations.deviceHealth(recentDeviceId)).isEqualTo("HEALTHY");
        assertThat(eventCapture.events.stream().filter(event -> event.deviceId().equals(staleDeviceId)).count())
                .isEqualTo(1);
    }

    @Test
    void FR13_theSweepNeverTouchesLastHeartbeatAtOnlyHealth() {
        String staleDeviceId = "dev_sweep_timestamp_it";
        // Truncated to microseconds -- Postgres's timestamptz column rounds to that precision, so
        // comparing the un-truncated nanosecond value after a round trip through the DB fails on
        // the sub-microsecond digits alone (confirmed by running this test before adding the
        // truncation: 582072800ns in, 582073000ns -- i.e. 582073us -- back out).
        Instant staleHeartbeat = Instant.now().minus(Duration.ofSeconds(10)).truncatedTo(ChronoUnit.MICROS);
        dbOperations.insertHealthyDevice(staleDeviceId, "+923211112224", staleHeartbeat);

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                assertThat(dbOperations.deviceHealth(staleDeviceId)).isEqualTo("UNHEALTHY"));

        assertThat(dbOperations.deviceLastHeartbeatAt(staleDeviceId)).isEqualTo(staleHeartbeat);
    }

    @TestConfiguration
    static class EventCaptureConfig {
        @Bean
        EventCapture eventCapture() {
            return new EventCapture();
        }
    }

    static class EventCapture {
        private final List<DeviceUnhealthy> events = new CopyOnWriteArrayList<>();

        @EventListener
        void on(DeviceUnhealthy event) {
            events.add(event);
        }
    }
}
