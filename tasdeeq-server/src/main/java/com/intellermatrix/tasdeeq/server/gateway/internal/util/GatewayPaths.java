package com.intellermatrix.tasdeeq.server.gateway.internal.util;

/**
 * Shared between {@code DeviceCredentialAuthFilter} (which must skip this exact path) and
 * {@code PairController} (which maps it) -- a single source so the two can never drift apart.
 */
public final class GatewayPaths {

    public static final String PAIR = "/gateway/v1/pair";

    private GatewayPaths() {
    }
}
