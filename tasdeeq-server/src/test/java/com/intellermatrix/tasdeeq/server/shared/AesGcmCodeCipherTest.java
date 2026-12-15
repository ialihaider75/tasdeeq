package com.intellermatrix.tasdeeq.server.shared;

import org.junit.jupiter.api.Test;

import java.util.Base64;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

class AesGcmCodeCipherTest {

    private static final String TEST_KEY = Base64.getEncoder().encodeToString(randomKeyBytes());

    @Test
    void decryptReversesEncrypt() {
        AesGcmCodeCipher cipher = new AesGcmCodeCipher(TEST_KEY);

        String ciphertext = cipher.encrypt("482193");

        assertThat(cipher.decrypt(ciphertext)).isEqualTo("482193");
    }

    @Test
    void encryptingTheSamePlaintextTwiceProducesDifferentCiphertext() {
        AesGcmCodeCipher cipher = new AesGcmCodeCipher(TEST_KEY);

        String first = cipher.encrypt("482193");
        String second = cipher.encrypt("482193");

        assertThat(first).isNotEqualTo(second);
    }

    @Test
    void rejectsAMissingKeyAtConstruction() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class, () -> new AesGcmCodeCipher(null));
    }

    @Test
    void rejectsAWrongLengthKeyAtConstruction() {
        String wrongLengthKey = Base64.getEncoder().encodeToString(new byte[20]);

        org.junit.jupiter.api.Assertions.assertThrows(
                IllegalStateException.class, () -> new AesGcmCodeCipher(wrongLengthKey));
    }

    private static byte[] randomKeyBytes() {
        byte[] key = new byte[32];
        new Random().nextBytes(key);
        return key;
    }
}
