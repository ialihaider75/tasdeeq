package com.intellermatrix.tasdeeq.server.shared;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class Sha256HashingTest {

    @Test
    void hashesConsistentlyForTheSameInput() {
        assertThat(Sha256Hashing.sha256Hex("abc")).isEqualTo(Sha256Hashing.sha256Hex("abc"));
    }

    @Test
    void producesTheKnownSha256HexDigest() {
        // Standard SHA-256 test vector for "abc".
        assertThat(Sha256Hashing.sha256Hex("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    void differentInputsHashDifferently() {
        assertThat(Sha256Hashing.sha256Hex("abc")).isNotEqualTo(Sha256Hashing.sha256Hex("abd"));
    }
}
