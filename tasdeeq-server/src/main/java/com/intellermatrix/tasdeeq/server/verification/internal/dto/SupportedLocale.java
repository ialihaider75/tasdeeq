package com.intellermatrix.tasdeeq.server.verification.internal.dto;

import java.util.Arrays;
import java.util.Optional;

/**
 * Named {@code SupportedLocale}, not {@code Locale}, to avoid colliding with
 * {@link java.util.Locale} (CLAUDE.md's naming-collision rule).
 */
public enum SupportedLocale {
    EN,
    UR;

    public static Optional<SupportedLocale> fromValue(String value) {
        return Arrays.stream(values()).filter(locale -> locale.name().equalsIgnoreCase(value)).findFirst();
    }
}
