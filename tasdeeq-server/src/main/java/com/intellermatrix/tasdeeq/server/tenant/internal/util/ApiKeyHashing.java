package com.intellermatrix.tasdeeq.server.tenant.internal.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * SHA-256 hashing shared by key issuance ({@code service}) and authentication ({@code security}),
 * so both sides never drift. A generic utility, not itself a security policy or config class —
 * hence its own package rather than {@code security}.
 */
public final class ApiKeyHashing {

    private ApiKeyHashing() {
    }

    public static String sha256Hex(String input) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
             byte[] hash = digest.digest(input.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 not available", e);
        }
    }
}
