package com.intellermatrix.tasdeeq.server.verification.internal.job;

import com.intellermatrix.tasdeeq.server.verification.internal.service.VerificationService;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;

/** Closes FR-7: a {@code PENDING} verification expires on its own after its TTL, with no
 * external trigger. Interval configurable via {@code tasdeeq.verification.expiry-sweep-interval}
 * (default {@code PT15S}, well under the default 10-minute TTL so a verification doesn't sit
 * expired-but-unflagged for long). */
@Component
class ExpirySweep {

    private final VerificationService verificationService;
    private final Clock clock;

    ExpirySweep(VerificationService verificationService, Clock clock) {
        this.verificationService = verificationService;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${tasdeeq.verification.expiry-sweep-interval:PT15S}")
    void sweep() {
        verificationService.expirePastDue(clock.instant());
    }
}
