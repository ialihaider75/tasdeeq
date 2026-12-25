package com.intellermatrix.tasdeeq.server.gateway.internal.service;

import com.intellermatrix.tasdeeq.server.gateway.DeviceRecovered;
import com.intellermatrix.tasdeeq.server.gateway.DeviceUnhealthy;
import com.intellermatrix.tasdeeq.server.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.event.EventListener;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Calls {@link HeartbeatService#sweepUnhealthyDevices} directly against a real Postgres row and
 * asserts on its returned count -- same shape as {@code VerificationServiceIT
 * #FR7_expirePastDueFlipsOnlyRowsPastTheGivenInstant} asserting on {@code
 * VerificationService#expirePastDue}'s return value. {@code UnhealthyDeviceSweepIT} already
 * proves the real {@code @Scheduled} trigger end-to-end; this proves the orchestrator's own count
 * is correct, independent of the scheduler.
 */
@Import(HeartbeatServiceIT.EventCaptureConfig.class)
class HeartbeatServiceIT extends IntegrationTestSupport {

    @Autowired
    private HeartbeatService heartbeatService;

    @Autowired
    private UnhealthyDeviceFlipper unhealthyDeviceFlipper;

    @Autowired
    private EventCapture eventCapture;

    @Test
    void FR13_aHeartbeatThatLandsBetweenTheSweepsQueryAndItsFlipMustNotBeOverwrittenBackToUnhealthy() {
        String deviceId = "dev_race_heartbeat_vs_sweep_it";
        Instant farPast = Instant.now().minus(Duration.ofHours(1));
        dbOperations.insertHealthyDevice(deviceId, "+923211112227", farPast);
        // The orchestrator would have computed this cutoff at query time, based on the stale
        // last_heartbeat_at seeded above -- comfortably past it, same as sweepUnhealthyDevices.
        Instant cutoff = Instant.now().minus(Duration.ofMinutes(3));

        // Simulates the heartbeat landing after the orchestrator's read but before the flip call.
        heartbeatService.recordHeartbeat(deviceId, "1.2.0", 80, "LTE", 3, 0);

        // The sweep's per-row flip now runs, acting on a decision made before the heartbeat above
        // landed -- this is the exact race HeartbeatService/UnhealthyDeviceFlipper must close.
        unhealthyDeviceFlipper.flipIfStillHealthy(deviceId, Instant.now(), cutoff);

        assertThat(dbOperations.deviceHealth(deviceId)).isEqualTo("HEALTHY");
    }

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

    /**
     * Same forced-overlap shape as {@code PairingServiceConcurrencyIT}, looped 15 times per this
     * project's zero-flaky-failure bar -- a single passing run proves nothing about a race this
     * narrow. Whichever side's atomic UPDATE actually commits first, the device must always end
     * up {@code HEALTHY} with a fresh timestamp (never stuck wrongly {@code UNHEALTHY}), and a
     * {@code DeviceUnhealthy} must never fire without a matching {@code DeviceRecovered} right
     * after it -- the flip losing the race to the heartbeat's own recovery branch is an
     * acceptable "flagged then immediately recovered" outcome; an orphaned {@code
     * DeviceUnhealthy} with no recovery is not.
     */
    @Test
    void FR13_concurrentHeartbeatAndSweepFlipNeverLeaveTheDeviceStuckWronglyUnhealthy() throws Exception {
        for (int i = 0; i < 15; i++) {
            String deviceId = "dev_concurrent_race_it_" + i;
            Instant farPast = Instant.now().minus(Duration.ofHours(1));
            dbOperations.insertHealthyDevice(deviceId, String.format("0321%07d", 2_000_000 + i), farPast);
            Instant cutoff = Instant.now().minus(Duration.ofMinutes(3));

            CountDownLatch bothReady = new CountDownLatch(2);
            ExecutorService executor = Executors.newFixedThreadPool(2);
            Callable<Void> heartbeatCall = () -> {
                bothReady.countDown();
                bothReady.await(5, TimeUnit.SECONDS);
                heartbeatService.recordHeartbeat(deviceId, "1.2.0", 80, "LTE", 3, 0);
                return null;
            };
            Callable<Void> flipCall = () -> {
                bothReady.countDown();
                bothReady.await(5, TimeUnit.SECONDS);
                unhealthyDeviceFlipper.flipIfStillHealthy(deviceId, Instant.now(), cutoff);
                return null;
            };

            List<Future<Void>> results;
            try {
                results = executor.invokeAll(List.of(heartbeatCall, flipCall));
            } finally {
                executor.shutdownNow();
            }
            for (Future<Void> result : results) {
                result.get(5, TimeUnit.SECONDS);
            }

            assertThat(dbOperations.deviceHealth(deviceId)).as("iteration %d", i).isEqualTo("HEALTHY");
            assertThat(dbOperations.deviceLastHeartbeatAt(deviceId)).as("iteration %d", i).isAfter(cutoff);
            long unhealthyCount = eventCapture.unhealthyEvents(deviceId).size();
            long recoveredCount = eventCapture.recoveredEvents(deviceId).size();
            assertThat(unhealthyCount).as("iteration %d: DeviceUnhealthy without a matching DeviceRecovered", i)
                    .isEqualTo(recoveredCount);
        }
    }

    /**
     * Two concurrent heartbeats for the same {@code UNHEALTHY} device (e.g. a client retry
     * overlapping the original in-flight request) -- the independent reviewer's finding after the
     * heartbeat-vs-sweep fix. {@code touchHeartbeatAndReportWhetherRecovered}'s two atomic
     * conditional UPDATEs can't tell "was it unhealthy a moment ago" apart from "someone else just
     * recovered it" without a lock across the read-decide-write: without one, the loser's {@code
     * recoverAndTouchHeartbeat} re-evaluates its WHERE against the winner's already-committed
     * HEALTHY row, matches nothing, and (with the old two-independent-UPDATE design) fell through
     * to a spurious 401. Looped 15 times per this project's zero-flaky-failure bar.
     */
    @Test
    void FR13_concurrentHeartbeatsRecoveringTheSameDeviceNeverThrowAndRecoverExactlyOnce() throws Exception {
        for (int i = 0; i < 15; i++) {
            String deviceId = "dev_concurrent_recovery_it_" + i;
            dbOperations.insertUnhealthyDevice(deviceId, String.format("0321%07d", 3_000_000 + i));

            CountDownLatch bothReady = new CountDownLatch(2);
            ExecutorService executor = Executors.newFixedThreadPool(2);
            Callable<Void> call = () -> {
                bothReady.countDown();
                bothReady.await(5, TimeUnit.SECONDS);
                heartbeatService.recordHeartbeat(deviceId, "1.2.0", 80, "LTE", 3, 0);
                return null;
            };

            List<Future<Void>> results;
            try {
                results = executor.invokeAll(List.of(call, call));
            } finally {
                executor.shutdownNow();
            }
            for (Future<Void> result : results) {
                // Must not throw -- a real, existing device recovering from UNHEALTHY must never
                // see its own concurrent retry rejected as an "unknown device".
                result.get(5, TimeUnit.SECONDS);
            }

            assertThat(dbOperations.deviceHealth(deviceId)).as("iteration %d", i).isEqualTo("HEALTHY");
            assertThat(eventCapture.recoveredEvents(deviceId).size()).as("iteration %d", i).isEqualTo(1);
        }
    }

    /**
     * The combined scenario neither of the two pairwise tests above exercises: several concurrent
     * heartbeats *and* the sweep's flip, all racing the same row at the same instant. Every write
     * path here (touchHeartbeatIfHealthy, the locked recovery read+write, markUnhealthyIfStillStale)
     * takes a lock on exactly one row and never acquires a second lock while holding the first --
     * deadlock needs a cycle of transactions each waiting on a *different* resource the other
     * holds, and with only one resource per transaction no such cycle can form. This loops 20
     * iterations with 3 concurrent heartbeat threads plus the flip, asserting zero exceptions from
     * any thread (which would surface a Postgres deadlock as a thrown
     * CannotAcquireLockException/PSQLException) and the same no-orphaned-event invariant as above.
     */
    @Test
    void FR13_multipleConcurrentHeartbeatsAndTheSweepFlipNeverRaceOrDeadlock() throws Exception {
        int heartbeatThreads = 3;
        for (int i = 0; i < 20; i++) {
            String deviceId = "dev_threeway_race_it_" + i;
            Instant farPast = Instant.now().minus(Duration.ofHours(1));
            dbOperations.insertHealthyDevice(deviceId, String.format("0321%07d", 4_000_000 + i), farPast);
            Instant cutoff = Instant.now().minus(Duration.ofMinutes(3));

            CountDownLatch allReady = new CountDownLatch(heartbeatThreads + 1);
            ExecutorService executor = Executors.newFixedThreadPool(heartbeatThreads + 1);
            List<Callable<Void>> calls = new ArrayList<>();
            for (int h = 0; h < heartbeatThreads; h++) {
                calls.add(() -> {
                    allReady.countDown();
                    allReady.await(5, TimeUnit.SECONDS);
                    heartbeatService.recordHeartbeat(deviceId, "1.2.0", 80, "LTE", 3, 0);
                    return null;
                });
            }
            calls.add(() -> {
                allReady.countDown();
                allReady.await(5, TimeUnit.SECONDS);
                unhealthyDeviceFlipper.flipIfStillHealthy(deviceId, Instant.now(), cutoff);
                return null;
            });

            List<Future<Void>> results;
            try {
                results = executor.invokeAll(calls);
            } finally {
                executor.shutdownNow();
            }
            for (Future<Void> result : results) {
                // No exception from any thread -- in particular, no deadlock.
                result.get(5, TimeUnit.SECONDS);
            }

            assertThat(dbOperations.deviceHealth(deviceId)).as("iteration %d", i).isEqualTo("HEALTHY");
            long unhealthyCount = eventCapture.unhealthyEvents(deviceId).size();
            long recoveredCount = eventCapture.recoveredEvents(deviceId).size();
            assertThat(unhealthyCount).as("iteration %d: DeviceUnhealthy without a matching DeviceRecovered", i)
                    .isEqualTo(recoveredCount);
        }
    }

    @TestConfiguration
    static class EventCaptureConfig {
        @Bean
        EventCapture eventCapture() {
            return new EventCapture();
        }
    }

    static class EventCapture {
        private final List<DeviceUnhealthy> unhealthyEvents = new CopyOnWriteArrayList<>();
        private final List<DeviceRecovered> recoveredEvents = new CopyOnWriteArrayList<>();

        @EventListener
        void on(DeviceUnhealthy event) {
            unhealthyEvents.add(event);
        }

        @EventListener
        void on(DeviceRecovered event) {
            recoveredEvents.add(event);
        }

        List<DeviceUnhealthy> unhealthyEvents(String deviceId) {
            return unhealthyEvents.stream().filter(e -> e.deviceId().equals(deviceId)).toList();
        }

        List<DeviceRecovered> recoveredEvents(String deviceId) {
            return recoveredEvents.stream().filter(e -> e.deviceId().equals(deviceId)).toList();
        }
    }
}
