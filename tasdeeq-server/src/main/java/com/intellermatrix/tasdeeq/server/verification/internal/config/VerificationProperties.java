package com.intellermatrix.tasdeeq.server.verification.internal.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * All {@code tasdeeq.verification.*} settings (spec §12.1), bound as one record and injected
 * wherever verification config is needed, rather than scattering {@code @Value} lookups across
 * the module's classes. {@code codeLength} lived under {@code tasdeeq.code.length} in the spec's
 * settings table, grouped there only by topic (settings "about the code") rather than by module
 * ownership -- it's moved here since {@code CodeGenerator} is its only reader.
 */
@ConfigurationProperties(prefix = "tasdeeq.verification")
public record VerificationProperties(Duration ttl, int codeGenerationMaxAttempts, int codeLength) {
}
