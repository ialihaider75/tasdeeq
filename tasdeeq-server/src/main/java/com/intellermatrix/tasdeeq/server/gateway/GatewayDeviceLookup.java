package com.intellermatrix.tasdeeq.server.gateway;

import java.util.Optional;

/**
 * A minimal read-only lookup other modules need without reaching into {@code gateway.internal}.
 * {@code verification}'s Redis code-index rebuilder (M2-T6) uses this to resolve a pending row's
 * {@code gatewayNumber} from the {@code gatewayDeviceId} it already stores.
 */
public interface GatewayDeviceLookup {

    Optional<String> gatewayNumberOf(String deviceId);
}
