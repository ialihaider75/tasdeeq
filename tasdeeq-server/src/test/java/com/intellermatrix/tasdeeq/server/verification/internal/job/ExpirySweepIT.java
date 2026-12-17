package com.intellermatrix.tasdeeq.server.verification.internal.job;

import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import com.intellermatrix.tasdeeq.server.support.IntegrationTestSupport;
import com.intellermatrix.tasdeeq.server.verification.internal.service.VerificationService;
import io.restassured.http.ContentType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static io.restassured.RestAssured.given;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.equalTo;

@TestPropertySource(properties = {
        "tasdeeq.verification.ttl=PT1S",
        "tasdeeq.verification.expiry-sweep-interval=PT1S"
})
class ExpirySweepIT extends IntegrationTestSupport {

    private static final String ADMIN_KEY = "test-admin-key";

    @Autowired
    private VerificationService verificationService;

    @Test
    void FR7_aPendingVerificationExpiresOnItsOwnAfterTheSweepRuns() {
        String appId =
                given()
                        .header("Authorization", "Bearer " + ADMIN_KEY)
                        .contentType(ContentType.JSON)
                        .body("""
                                { "name": "expirysweep", "displayName": "expirysweep" }
                                """)
                        .when()
                        .post("/admin/v1/apps")
                        .then()
                        .statusCode(201)
                        .extract().path("id");

        String apiKey =
                given()
                        .header("Authorization", "Bearer " + ADMIN_KEY)
                        .when()
                        .post("/admin/v1/apps/" + appId + "/keys")
                        .then()
                        .statusCode(201)
                        .extract().path("key");

        String id =
                given()
                        .header("Authorization", "Bearer " + apiKey)
                        .contentType(ContentType.JSON)
                        .body("{}")
                        .when()
                        .post("/v1/verifications")
                        .then()
                        .statusCode(201)
                        .extract().path("id");

        await().atMost(Duration.ofSeconds(10)).untilAsserted(() ->
                given()
                        .header("Authorization", "Bearer " + apiKey)
                        .when()
                        .get("/v1/verifications/" + id)
                        .then()
                        .statusCode(200)
                        .body("status", equalTo("EXPIRED")));
    }

    /**
     * The realistic race for a single-instance deployment isn't two sweep ticks against each
     * other -- {@code @Scheduled(fixedDelay = ...)} never starts the next tick until the previous
     * one finishes, so the sweep can't overlap itself. It's a {@code cancel} request (an HTTP
     * thread) landing on the same row the scheduler thread is expiring at the same moment. This
     * forces that exact race on one row, plus a second, unrelated due row in the same sweep
     * batch, to prove one row losing the race doesn't cost the other row its legitimate expiry,
     * and that the loser of the race (whichever side it is) only ever sees the ordinary,
     * already-mapped "not pending anymore" outcome -- never a raw deadlock or constraint error.
     * Both {@code cancel} and the sweep lock the row before deciding anything (CLAUDE.md note on
     * {@code VerificationService#cancel}): an earlier version that locked only the sweep's side
     * still deadlocked here, confirmed by running this test repeatedly.
     */
    @Test
    void FR7_aConcurrentCancelOnOneRowDoesNotStopTheSweepFromExpiringAnotherInTheSameBatch() throws Exception {
        String clientAppId = "app_expiry_race_it";
        String racedId = "ver_expiry_race_it";
        String untouchedId = "ver_expiry_untouched_it";
        dbOperations.insertClientApp(clientAppId, "expiry-race-it");
        dbOperations.insertPendingVerification(racedId, clientAppId, "unused-code-enc", Instant.EPOCH);
        dbOperations.insertPendingVerification(untouchedId, clientAppId, "unused-code-enc", Instant.EPOCH);

        CountDownLatch bothReady = new CountDownLatch(2);
        CountDownLatch release = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        AtomicReference<Exception> cancelUnexpectedException = new AtomicReference<>();
        AtomicReference<Exception> sweepException = new AtomicReference<>();
        try {
            Instant now = Instant.now();
            Future<?> cancelCall = executor.submit(() -> {
                bothReady.countDown();
                awaitLatch(release);
                try {
                    verificationService.cancel(clientAppId, racedId);
                } catch (TsqApiException expectedIfTheSweepWonTheRace) {
                    // 409 verification_not_pending -- the sweep committed EXPIRED first.
                } catch (Exception unexpected) {
                    cancelUnexpectedException.set(unexpected);
                }
            });
            Future<?> sweepCall = executor.submit(() -> {
                bothReady.countDown();
                awaitLatch(release);
                try {
                    verificationService.expirePastDue(now);
                } catch (Exception e) {
                    sweepException.set(e);
                }
            });

            bothReady.await(5, TimeUnit.SECONDS);
            release.countDown();
            cancelCall.get(5, TimeUnit.SECONDS);
            sweepCall.get(5, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        assertThat(cancelUnexpectedException.get()).isNull();
        assertThat(sweepException.get()).isNull();
        assertThat(dbOperations.countVerificationEvents(untouchedId)).isEqualTo(1);
        assertThat(dbOperations.verificationEventTypes(untouchedId)).containsExactly("EXPIRED");
        assertThat(dbOperations.countVerificationEvents(racedId)).isEqualTo(1);
    }

    private void awaitLatch(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new RuntimeException(e);
        }
    }
}
