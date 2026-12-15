package com.intellermatrix.tasdeeq.server.shared;

/**
 * The prefixed-ULID id types used across every module (spec §7, CLAUDE.md "IDs: prefixed ULIDs").
 * {@code API_KEY} isn't named in the spec's own prefix list — a consistent completion of the
 * pattern (M1-design.md), not a spec value.
 */
public enum IdPrefix {

    VERIFICATION("ver_"),
    CLIENT_APP("app_"),
    API_KEY("key_"),
    DEVICE("dev_"),
    EVENT("evt_");

    private final String value;

    IdPrefix(String value) {
        this.value = value;
    }

    public String value() {
        return value;
    }
}
