package com.intellermatrix.tasdeeq.server.verification.internal.service;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.intellermatrix.tasdeeq.server.shared.AesGcmCodeCipher;
import com.intellermatrix.tasdeeq.server.shared.ErrorCode;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import com.intellermatrix.tasdeeq.server.support.IntegrationTestSupport;
import com.intellermatrix.tasdeeq.server.verification.internal.dto.CreateCommand;
import com.intellermatrix.tasdeeq.server.verification.internal.dto.VerificationView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class VerificationServiceIT extends IntegrationTestSupport {

    private static final String CLIENT_APP_ID = "app_ver_svc_it";

    @Autowired
    private VerificationService verificationService;

    @Autowired
    private AesGcmCodeCipher codeCipher;

    @Autowired
    private StringRedisTemplate redisTemplate;

    private ListAppender<ILoggingEvent> logCapture;

    @BeforeEach
    void seedClientApp() {
        dbOperations.insertClientApp(CLIENT_APP_ID, "ver-svc-it");

        logCapture = new ListAppender<>();
        logCapture.start();
        ((Logger) LoggerFactory.getLogger(VerificationService.class)).addAppender(logCapture);
    }

    @AfterEach
    void detachLogCapture() {
        ((Logger) LoggerFactory.getLogger(VerificationService.class)).detachAppender(logCapture);
    }

    @Test
    void FR1_createsAPendingVerificationWithOneCreatedEventAndAMatchingRedisCode() {
        VerificationView view = verificationService.create(CLIENT_APP_ID, new CreateCommand(
                "03001234567", null, "user_1", "en", null));

        assertThat(view.status()).isEqualTo("PENDING");
        assertThat(view.claimedNumber()).isEqualTo("+923001234567");
        assertThat(dbOperations.countVerificationEvents(view.id())).isEqualTo(1);
        assertThat(dbOperations.verificationEventTypes(view.id())).containsExactly("CREATED");
        assertThat(dbOperations.verificationEventPayload(view.id(), 1)).contains(CLIENT_APP_ID);
        assertThat(dbOperations.verificationLocale(view.id())).isEqualTo("EN");

        String codeEnc = dbOperations.verificationCodeEnc(view.id());
        String plainCode = codeCipher.decrypt(codeEnc);
        assertThat(redisTemplate.opsForValue().get(String.format("tsq:code:%s", plainCode))).isEqualTo(view.id());

        assertThat(logCapture.list)
                .extracting(ILoggingEvent::getFormattedMessage)
                .noneMatch(message -> message.contains(plainCode));
    }

    @Test
    void FR1_rejectsAnUnknownChannelAsValidationFailed() {
        assertThatThrownBy(() -> verificationService.create(CLIENT_APP_ID, new CreateCommand(
                null, List.of("CARRIER_PIGEON"), null, null, null)))
                .isInstanceOf(TsqApiException.class)
                .satisfies(e -> {
                    TsqApiException tsqApiException = (TsqApiException) e;
                    assertThat(tsqApiException.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(tsqApiException.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                });
    }

    @Test
    void FR1_rejectsANullChannelElementAsValidationFailed() {
        List<String> channelsWithANullElement = new ArrayList<>();
        channelsWithANullElement.add("SMS_REVERSE");
        channelsWithANullElement.add(null);

        assertThatThrownBy(() -> verificationService.create(CLIENT_APP_ID, new CreateCommand(
                null, channelsWithANullElement, null, null, null)))
                .isInstanceOf(TsqApiException.class)
                .satisfies(e -> {
                    TsqApiException tsqApiException = (TsqApiException) e;
                    assertThat(tsqApiException.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(tsqApiException.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                });
    }

    @Test
    void FR1_rejectsAnUnknownLocaleAsValidationFailed() {
        assertThatThrownBy(() -> verificationService.create(CLIENT_APP_ID, new CreateCommand(
                null, null, null, "fr", null)))
                .isInstanceOf(TsqApiException.class)
                .satisfies(e -> {
                    TsqApiException tsqApiException = (TsqApiException) e;
                    assertThat(tsqApiException.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(tsqApiException.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                });
    }

    @Test
    void FR1_rejectsAnUnknownPlatformAsValidationFailed() {
        assertThatThrownBy(() -> verificationService.create(CLIENT_APP_ID, new CreateCommand(
                null, null, null, null, "blackberry")))
                .isInstanceOf(TsqApiException.class)
                .satisfies(e -> {
                    TsqApiException tsqApiException = (TsqApiException) e;
                    assertThat(tsqApiException.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(tsqApiException.code()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                });
    }

    @Test
    void FR11_getReturnsTheVerificationOnlyForTheOwningApp() {
        VerificationView created = verificationService.create(CLIENT_APP_ID, new CreateCommand(
                null, null, null, null, null));

        VerificationView fetched = verificationService.get(CLIENT_APP_ID, created.id());
        assertThat(fetched.id()).isEqualTo(created.id());

        dbOperations.insertClientApp("app_other", "other-app");
        assertThatThrownBy(() -> verificationService.get("app_other", created.id()))
                .isInstanceOf(TsqApiException.class)
                .satisfies(e -> {
                    TsqApiException tsqApiException = (TsqApiException) e;
                    assertThat(tsqApiException.status()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(tsqApiException.code()).isEqualTo(ErrorCode.NOT_FOUND);
                });
    }

    @Test
    void FR9_cancelAppendsAnEventAndFlipsStatusButOnlyFromPending() {
        VerificationView created = verificationService.create(CLIENT_APP_ID, new CreateCommand(
                null, null, null, null, null));

        VerificationView cancelled = verificationService.cancel(CLIENT_APP_ID, created.id());

        assertThat(cancelled.status()).isEqualTo("CANCELLED");
        assertThat(dbOperations.verificationEventTypes(created.id())).containsExactly("CREATED", "CANCELLED");
        assertThat(dbOperations.verificationEventPayload(created.id(), 2)).contains(CLIENT_APP_ID);

        assertThatThrownBy(() -> verificationService.cancel(CLIENT_APP_ID, created.id()))
                .isInstanceOf(TsqApiException.class)
                .satisfies(e -> {
                    TsqApiException tsqApiException = (TsqApiException) e;
                    assertThat(tsqApiException.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(tsqApiException.code()).isEqualTo(ErrorCode.VERIFICATION_NOT_PENDING);
                });
    }

    @Test
    void FR7_expirePastDueFlipsOnlyRowsPastTheGivenInstant() {
        VerificationView created = verificationService.create(CLIENT_APP_ID, new CreateCommand(
                null, null, null, null, null));

        int expiredWhenNotDue = verificationService.expirePastDue(Instant.EPOCH);
        assertThat(expiredWhenNotDue).isZero();
        assertThat(verificationService.get(CLIENT_APP_ID, created.id()).status()).isEqualTo("PENDING");

        int expiredWhenDue = verificationService.expirePastDue(Instant.now().plus(Duration.ofDays(1)));
        assertThat(expiredWhenDue).isEqualTo(1);
        assertThat(verificationService.get(CLIENT_APP_ID, created.id()).status()).isEqualTo("EXPIRED");
        assertThat(dbOperations.verificationEventTypes(created.id())).containsExactly("CREATED", "EXPIRED");
        assertThat(dbOperations.verificationEventPayload(created.id(), 2)).contains("system");
    }
}
