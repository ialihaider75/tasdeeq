package com.intellermatrix.tasdeeq.server.verification.internal.dto;

import java.util.Arrays;
import java.util.Optional;

public enum Platform {
    ANDROID,
    IOS,
    WEB;

    public static Optional<Platform> fromValue(String value) {
        return Arrays.stream(values()).filter(platform -> platform.name().equalsIgnoreCase(value)).findFirst();
    }
}
