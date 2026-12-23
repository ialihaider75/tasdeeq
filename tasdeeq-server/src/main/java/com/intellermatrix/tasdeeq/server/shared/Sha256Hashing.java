package com.intellermatrix.tasdeeq.server.shared;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * SHA-256 hashing shared by every module that stores a secret hashed and compares against it
 * later -- {@code tenant} (API keys) and {@code gateway} (device credentials) both need the exact
 * same hash on the issuing and the authenticating side, so this lives once in {@code shared}
 * rather than duplicated per module. A generic utility, not itself a security policy or config
 * class -- lives directly in {@code shared}'s root package (not a {@code shared.util}
 * sub-package) because Spring Modulith only exposes a module's root package to other modules;
 * {@code shared} itself has no {@code internal} layering (its own package-info: "Library only"),
 * so every type other modules need to call sits at this level, same as {@code PhoneNumbers}/
 * {@code IdGenerator}/{@code TsqApiException}.
 */
public final class Sha256Hashing {

    private Sha256Hashing() {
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
