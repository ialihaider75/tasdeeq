package com.intellermatrix.tasdeeq.server.verification.internal.service;

import com.intellermatrix.tasdeeq.server.ratelimit.RateLimitDecision;
import com.intellermatrix.tasdeeq.server.ratelimit.RateLimitScope;
import com.intellermatrix.tasdeeq.server.ratelimit.RateLimiter;
import com.intellermatrix.tasdeeq.server.shared.PhoneNumbers;
import com.intellermatrix.tasdeeq.server.shared.RateLimitedException;
import com.intellermatrix.tasdeeq.server.verification.internal.dto.CreateCommand;
import com.intellermatrix.tasdeeq.server.verification.internal.dto.VerificationView;
import org.springframework.stereotype.Service;

/**
 * The create-time rate-limit policy (FR-19). {@code VerificationController} only extracts the
 * request and calls one service method (CLAUDE.md's controller-thinness rule) -- deciding
 * whether a bucket is exhausted and throwing on it is a policy decision, not pure delegation, so
 * it can't live in the controller. It's also kept out of {@link VerificationService} itself:
 * rate limiting is an API-abuse-prevention concern tied to the HTTP request (the caller's IP),
 * not part of the verification aggregate's own domain logic, and folding it in would give every
 * method on that service an unrelated infra dependency only {@code create} actually needs.
 */
@Service
public class RateLimitedVerificationCreator {

    private final RateLimiter rateLimiter;
    private final VerificationService verificationService;

    public RateLimitedVerificationCreator(RateLimiter rateLimiter, VerificationService verificationService) {
        this.rateLimiter = rateLimiter;
        this.verificationService = verificationService;
    }

    /**
     * Checks {@link RateLimitScope#CREATE_APP}/{@link RateLimitScope#CREATE_NUMBER}/
     * {@link RateLimitScope#CREATE_IP} in that order, throwing on the first exhausted bucket;
     * {@code CREATE_NUMBER} is skipped cleanly when no claimed number was sent (Review Focus:
     * unclaimed-mode rate limiting must not throw on the missing scope). The claimed number is
     * normalised to E.164 before it's used as the bucket key -- per CLAUDE.md's phone-number
     * rule, two raw formats of the same real number (e.g. {@code "03001234567"} vs.
     * {@code "+923001234567"}) must share one bucket, not get one each. {@link
     * VerificationService#create} still normalises {@code cmd} itself too, for callers that
     * invoke it directly; that second normalisation is a cheap no-op on an already-E.164 string.
     * Only calls through to {@link VerificationService#create} once every bucket allows.
     */
    public VerificationView create(String clientAppId, CreateCommand cmd, String remoteAddr) {
        String claimedNumber = cmd.claimedNumber() != null ? PhoneNumbers.normalize(cmd.claimedNumber()) : null;
        consumeOrThrow(RateLimitScope.CREATE_APP, clientAppId);
        if (claimedNumber != null) {
            consumeOrThrow(RateLimitScope.CREATE_NUMBER, claimedNumber);
        }
        consumeOrThrow(RateLimitScope.CREATE_IP, remoteAddr);
        return verificationService.create(clientAppId, cmd);
    }

    private void consumeOrThrow(RateLimitScope scope, String key) {
        RateLimitDecision decision = rateLimiter.tryConsume(scope, key);
        if (!decision.allowed()) {
            throw new RateLimitedException(decision.retryAfter());
        }
    }
}
