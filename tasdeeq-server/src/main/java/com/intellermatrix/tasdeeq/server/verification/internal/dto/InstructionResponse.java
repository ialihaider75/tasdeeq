package com.intellermatrix.tasdeeq.server.verification.internal.dto;

import java.util.Map;

/**
 * Declared now so the create response's shape doesn't change again once a real channel exists
 * (M1-design.md) -- never populated in M1, since {@code channel} stays empty until M2.
 */
public record InstructionResponse(
        String channel, String to, String body, String link, Map<String, String> links, String displayText) {
}
