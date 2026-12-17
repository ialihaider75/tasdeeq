package com.intellermatrix.tasdeeq.server.verification.internal.service;

import com.intellermatrix.tasdeeq.server.ratelimit.RateLimitDecision;
import com.intellermatrix.tasdeeq.server.ratelimit.RateLimitScope;
import com.intellermatrix.tasdeeq.server.ratelimit.RateLimiter;
import com.intellermatrix.tasdeeq.server.shared.RateLimitedException;
import com.intellermatrix.tasdeeq.server.verification.internal.dto.CreateCommand;
import com.intellermatrix.tasdeeq.server.verification.internal.dto.VerificationView;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RateLimitedVerificationCreatorTest {

    private static final RateLimitDecision ALLOWED = new RateLimitDecision(true, Duration.ZERO);

    @Mock
    private RateLimiter rateLimiter;

    @Mock
    private VerificationService verificationService;

    private RateLimitedVerificationCreator creator;

    @BeforeEach
    void setUp() {
        creator = new RateLimitedVerificationCreator(rateLimiter, verificationService);
    }

    @Test
    void FR19_delegatesToVerificationServiceWhenEveryBucketAllows() {
        when(rateLimiter.tryConsume(any(), any())).thenReturn(ALLOWED);
        CreateCommand cmd = new CreateCommand("+923001234567", null, null, null, null);
        VerificationView expected = new VerificationView("ver_1", "PENDING", Instant.now(), "+923001234567", null);
        when(verificationService.create("app_1", cmd)).thenReturn(expected);

        VerificationView result = creator.create("app_1", cmd, "127.0.0.1");

        assertThat(result).isEqualTo(expected);
        verify(rateLimiter).tryConsume(RateLimitScope.CREATE_APP, "app_1");
        verify(rateLimiter).tryConsume(RateLimitScope.CREATE_NUMBER, "+923001234567");
        verify(rateLimiter).tryConsume(RateLimitScope.CREATE_IP, "127.0.0.1");
    }

    @Test
    void FR19_normalizesTheClaimedNumberBeforeUsingItAsTheRateLimitKey() {
        when(rateLimiter.tryConsume(any(), any())).thenReturn(ALLOWED);
        CreateCommand cmd = new CreateCommand("0300 123 4567", null, null, null, null);
        VerificationView expected = new VerificationView("ver_1", "PENDING", Instant.now(), "+923001234567", null);
        when(verificationService.create("app_1", cmd)).thenReturn(expected);

        creator.create("app_1", cmd, "127.0.0.1");

        // Raw request formats ("0300 123 4567", "+923001234567", "00923001234567", ...) are the
        // same real number -- the bucket key must be the normalised form so they all share one
        // bucket, not one each (CLAUDE.md: always normalise through PhoneNumbers before compare).
        verify(rateLimiter).tryConsume(RateLimitScope.CREATE_NUMBER, "+923001234567");
    }

    @Test
    void FR19_skipsTheNumberScopeCleanlyWhenNoClaimedNumberWasSent() {
        when(rateLimiter.tryConsume(any(), any())).thenReturn(ALLOWED);
        CreateCommand cmd = new CreateCommand(null, null, null, null, null);
        VerificationView expected = new VerificationView("ver_1", "PENDING", Instant.now(), null, null);
        when(verificationService.create("app_1", cmd)).thenReturn(expected);

        VerificationView result = creator.create("app_1", cmd, "127.0.0.1");

        assertThat(result).isEqualTo(expected);
        verify(rateLimiter, never()).tryConsume(eq(RateLimitScope.CREATE_NUMBER), any());
    }

    @Test
    void FR19_rejectsOnAnExhaustedAppBucketWithoutEverCallingVerificationService() {
        when(rateLimiter.tryConsume(RateLimitScope.CREATE_APP, "app_1"))
                .thenReturn(new RateLimitDecision(false, Duration.ofSeconds(30)));
        CreateCommand cmd = new CreateCommand(null, null, null, null, null);

        assertThatThrownBy(() -> creator.create("app_1", cmd, "127.0.0.1"))
                .isInstanceOf(RateLimitedException.class)
                .satisfies(e -> assertThat(((RateLimitedException) e).retryAfter()).isEqualTo(Duration.ofSeconds(30)));
        verify(verificationService, never()).create(any(), any());
    }

    @Test
    void FR19_rejectsOnAnExhaustedNumberBucketWithoutEverCallingVerificationService() {
        when(rateLimiter.tryConsume(RateLimitScope.CREATE_APP, "app_1")).thenReturn(ALLOWED);
        when(rateLimiter.tryConsume(RateLimitScope.CREATE_NUMBER, "+923001234567"))
                .thenReturn(new RateLimitDecision(false, Duration.ofSeconds(30)));
        CreateCommand cmd = new CreateCommand("+923001234567", null, null, null, null);

        assertThatThrownBy(() -> creator.create("app_1", cmd, "127.0.0.1"))
                .isInstanceOf(RateLimitedException.class);
        verify(verificationService, never()).create(any(), any());
    }

    @Test
    void FR19_rejectsOnAnExhaustedIpBucketWithoutEverCallingVerificationService() {
        when(rateLimiter.tryConsume(RateLimitScope.CREATE_APP, "app_1")).thenReturn(ALLOWED);
        when(rateLimiter.tryConsume(RateLimitScope.CREATE_IP, "127.0.0.1"))
                .thenReturn(new RateLimitDecision(false, Duration.ofSeconds(30)));
        CreateCommand cmd = new CreateCommand(null, null, null, null, null);

        assertThatThrownBy(() -> creator.create("app_1", cmd, "127.0.0.1"))
                .isInstanceOf(RateLimitedException.class);
        verify(verificationService, never()).create(any(), any());
    }
}
