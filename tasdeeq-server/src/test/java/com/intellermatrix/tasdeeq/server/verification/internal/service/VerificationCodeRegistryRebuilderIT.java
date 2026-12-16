package com.intellermatrix.tasdeeq.server.verification.internal.service;

import com.intellermatrix.tasdeeq.server.shared.AesGcmCodeCipher;
import com.intellermatrix.tasdeeq.server.shared.IdGenerator;
import com.intellermatrix.tasdeeq.server.shared.IdPrefix;
import com.intellermatrix.tasdeeq.server.support.IntegrationTestSupport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;

class VerificationCodeRegistryRebuilderIT extends IntegrationTestSupport {

    private static final String CLIENT_APP_ID = "app_rebuilder_it";

    @Autowired
    private VerificationCodeRegistryRebuilder rebuilder;

    @Autowired
    private AesGcmCodeCipher codeCipher;

    @Autowired
    private IdGenerator idGenerator;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @BeforeEach
    void seedClientApp() {
        dbOperations.insertClientApp(CLIENT_APP_ID, "rebuilder-it");
    }

    @Test
    void rebuildsTheRedisRegistryFromPendingRowsOnStartup() {
        String verificationId = idGenerator.newId(IdPrefix.VERIFICATION);
        String code = "482193";
        dbOperations.insertPendingVerification(
                verificationId, CLIENT_APP_ID, codeCipher.encrypt(code), Instant.now().plus(Duration.ofMinutes(10)));

        assertThat(redisTemplate.opsForValue().get(String.format("tsq:code:%s", code))).isNull();

        rebuilder.run(new DefaultApplicationArguments());

        assertThat(redisTemplate.opsForValue().get(String.format("tsq:code:%s", code))).isEqualTo(verificationId);
    }

    @Test
    void skipsARowAlreadyPastDue() {
        String verificationId = idGenerator.newId(IdPrefix.VERIFICATION);
        String code = "771234";
        dbOperations.insertPendingVerification(
                verificationId, CLIENT_APP_ID, codeCipher.encrypt(code), Instant.now().minus(Duration.ofMinutes(1)));

        rebuilder.run(new DefaultApplicationArguments());

        assertThat(redisTemplate.opsForValue().get(String.format("tsq:code:%s", code))).isNull();
    }
}
