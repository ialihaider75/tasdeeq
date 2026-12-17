package com.intellermatrix.tasdeeq.server.verification.internal.service;

import com.intellermatrix.tasdeeq.server.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.Instant;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * M1-design.md's original anti-goal named two scenarios: "two sweep ticks, or a future second
 * server instance" racing the same row. {@code ExpirySweepIT} proves the realistic one for a
 * single in-process scheduler (cancel vs. sweep); this proves the locking mechanism itself --
 * {@code VerificationRepository.findByIdForUpdate} -- correctly serialises two concurrent callers
 * of {@link PendingVerificationExpirer#expireIfStillPending} on the same row, independent of what
 * triggers each call. A Postgres row lock doesn't care whether the two blocked transactions come
 * from the same JVM or two different server instances hitting the same database -- this is the
 * same proof either way.
 */
class PendingVerificationExpirerIT extends IntegrationTestSupport {

    @Autowired
    private PendingVerificationExpirer pendingVerificationExpirer;

    @Test
    void FR7_twoConcurrentCallersExpireTheSameRowExactlyOnce() throws Exception {
        String clientAppId = "app_two_expirers_it";
        String id = "ver_two_expirers_it";
        dbOperations.insertClientApp(clientAppId, "two-expirers-it");
        dbOperations.insertPendingVerification(id, clientAppId, "unused-code-enc", Instant.EPOCH);

        Instant now = Instant.now();
        CountDownLatch bothReady = new CountDownLatch(2);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        Callable<Boolean> call = () -> {
            bothReady.countDown();
            bothReady.await(5, TimeUnit.SECONDS);
            return pendingVerificationExpirer.expireIfStillPending(id, now);
        };

        List<Future<Boolean>> results;
        try {
            results = executor.invokeAll(List.of(call, call));
        } finally {
            executor.shutdownNow();
        }

        boolean first = results.get(0).get(5, TimeUnit.SECONDS);
        boolean second = results.get(1).get(5, TimeUnit.SECONDS);
        assertThat(first ^ second).as("exactly one of the two concurrent calls should expire the row").isTrue();

        assertThat(dbOperations.countVerificationEvents(id)).isEqualTo(1);
        assertThat(dbOperations.verificationEventTypes(id)).containsExactly("EXPIRED");
    }
}
