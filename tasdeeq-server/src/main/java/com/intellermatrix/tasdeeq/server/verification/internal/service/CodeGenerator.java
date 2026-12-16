package com.intellermatrix.tasdeeq.server.verification.internal.service;

import com.intellermatrix.tasdeeq.server.verification.internal.config.VerificationProperties;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;
import java.time.Duration;

/**
 * Generates numeric verification codes, retrying on a live collision against
 * {@link VerificationCodeRegistry} (FR-2), up to {@link
 * VerificationProperties#codeGenerationMaxAttempts()}.
 */
@Component
public class CodeGenerator {

    private static final SecureRandom RANDOM = new SecureRandom();

    private final VerificationCodeRegistry codeRegistry;
    private final VerificationProperties verificationProperties;

    public CodeGenerator(VerificationCodeRegistry codeRegistry, VerificationProperties verificationProperties) {
        this.codeRegistry = codeRegistry;
        this.verificationProperties = verificationProperties;
    }

    public String generate(String verificationId, Duration ttl) {
        int maxAttempts = verificationProperties.codeGenerationMaxAttempts();
        for (int attempt = 0; attempt < maxAttempts; attempt++) {
            String candidate = randomDigits();
            if (codeRegistry.reserve(candidate, verificationId, ttl)) {
                return candidate;
            }
        }
        throw new IllegalStateException(
                String.format("Could not generate a unique verification code after %d attempts", maxAttempts));
    }

    private String randomDigits() {
        int codeLength = verificationProperties.codeLength();
        StringBuilder digits = new StringBuilder(codeLength);
        for (int i = 0; i < codeLength; i++) {
            digits.append(RANDOM.nextInt(10));
        }
        return digits.toString();
    }
}
