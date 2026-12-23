package com.intellermatrix.tasdeeq.server.gateway.internal.service;

import com.intellermatrix.tasdeeq.server.gateway.internal.dto.PairResponse;
import com.intellermatrix.tasdeeq.server.shared.ErrorCode;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import com.intellermatrix.tasdeeq.server.support.IntegrationTestSupport;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves the race flagged during M2-T1 review is closed: two concurrent {@code
 * POST /gateway/v1/pair} calls presenting the *same* raw token (a client retry after a lost
 * response, or someone racing a captured pairing token/QR code) must never both redeem it.
 * Looped 15 times, per this project's standing zero-flaky-failure bar (M1-T6/M1-T8) -- a single
 * passing run proves nothing about a race this narrow. Same {@code CountDownLatch} shape as
 * {@code PendingVerificationExpirerIT}, which proved the same kind of guarantee for
 * {@code VerificationRepository.findByIdForUpdate}.
 */
class PairingServiceConcurrencyIT extends IntegrationTestSupport {

    @Autowired
    private PairingService pairingService;

    @Test
    void FR12_twoConcurrentPairAttemptsWithTheSameTokenSucceedExactlyOnce() throws Exception {
        for (int i = 0; i < 15; i++) {
            String token = pairingService.createPairingToken("race-label-" + i).token();
            // A distinct number per iteration -- gateway_device.gateway_number is UNIQUE
            // (M2-T1 review), so reusing one number across iterations would make the winning
            // racer fail on *that* constraint from iteration 1 onward, not prove anything about
            // the token-redemption race this test actually targets.
            String gatewayNumber = String.format("0321%07d", 1_000_000 + i);

            CountDownLatch bothReady = new CountDownLatch(2);
            ExecutorService executor = Executors.newFixedThreadPool(2);
            Callable<PairResponse> call = () -> {
                bothReady.countDown();
                bothReady.await(5, TimeUnit.SECONDS);
                return pairingService.pair(token, gatewayNumber, null, null);
            };

            List<Future<PairResponse>> results;
            try {
                results = executor.invokeAll(List.of(call, call));
            } finally {
                executor.shutdownNow();
            }

            int successes = 0;
            int rejections = 0;
            for (Future<PairResponse> result : results) {
                try {
                    result.get(5, TimeUnit.SECONDS);
                    successes++;
                } catch (ExecutionException e) {
                    // Must be rejected for the *correct* reason (the token is already used) --
                    // not incidentally via gateway_device.label's unrelated unique constraint,
                    // which would mean the loser actually inserted a row before failing, not that
                    // the lock ever stopped it from attempting to.
                    assertThat(e.getCause()).as("iteration %d", i).isInstanceOf(TsqApiException.class);
                    assertThat(((TsqApiException) e.getCause()).code())
                            .as("iteration %d", i).isEqualTo(ErrorCode.PAIRING_TOKEN_INVALID);
                    rejections++;
                }
            }
            assertThat(successes).as("iteration %d: exactly one pairing should succeed", i).isEqualTo(1);
            assertThat(rejections).as("iteration %d: exactly one pairing should be rejected", i).isEqualTo(1);
        }
    }
}
