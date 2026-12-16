package com.intellermatrix.tasdeeq.server.verification.internal.dto;

import java.util.Arrays;
import java.util.Optional;

/**
 * The known channel vocabulary (spec §12.2), validated on create but not yet acted on -- the
 * {@code channel} module that will actually build instructions from these stays empty until M2
 * (M1-design.md non-goal). Lives here, not in {@code channel}, for exactly that reason.
 */
public enum Channel {
    SMS_REVERSE,
    WHATSAPP_REVERSE,
    SMS_OUTBOUND;

    public static Optional<Channel> fromValue(String value) {
        return Arrays.stream(values()).filter(channel -> channel.name().equalsIgnoreCase(value)).findFirst();
    }
}
