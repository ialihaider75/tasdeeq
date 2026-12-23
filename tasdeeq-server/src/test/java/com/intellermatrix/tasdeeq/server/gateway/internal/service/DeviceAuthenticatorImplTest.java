package com.intellermatrix.tasdeeq.server.gateway.internal.service;

import com.intellermatrix.tasdeeq.server.gateway.ResolvedDevice;
import com.intellermatrix.tasdeeq.server.gateway.internal.entity.DeviceHealth;
import com.intellermatrix.tasdeeq.server.gateway.internal.entity.GatewayDeviceEntity;
import com.intellermatrix.tasdeeq.server.gateway.internal.repository.GatewayDeviceRepository;
import com.intellermatrix.tasdeeq.server.shared.Sha256Hashing;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DeviceAuthenticatorImplTest {

    private static final String CREDENTIAL = "abcdefghijklmnop";
    private static final String HASH = Sha256Hashing.sha256Hex(CREDENTIAL);

    @Mock
    private GatewayDeviceRepository gatewayDeviceRepository;

    @Test
    void authenticatesAValidUnrevokedCredential() {
        GatewayDeviceEntity device = new GatewayDeviceEntity(
                "dev_1", "pixel-1", "+923211234567", HASH, null, null, DeviceHealth.HEALTHY, Instant.now());
        when(gatewayDeviceRepository.findByCredentialHash(HASH)).thenReturn(Optional.of(device));
        DeviceAuthenticatorImpl authenticator = new DeviceAuthenticatorImpl(gatewayDeviceRepository);

        ResolvedDevice resolved = authenticator.authenticate("Device " + CREDENTIAL);

        assertThat(resolved.deviceId()).isEqualTo("dev_1");
        assertThat(resolved.gatewayNumber()).isEqualTo("+923211234567");
    }

    @Test
    void FR12_rejectsAMissingAuthorizationHeader() {
        DeviceAuthenticatorImpl authenticator = new DeviceAuthenticatorImpl(gatewayDeviceRepository);

        assertThatThrownBy(() -> authenticator.authenticate(null)).isInstanceOf(TsqApiException.class);
    }

    @Test
    void FR12_rejectsAHeaderWithTheWrongScheme() {
        DeviceAuthenticatorImpl authenticator = new DeviceAuthenticatorImpl(gatewayDeviceRepository);

        assertThatThrownBy(() -> authenticator.authenticate("Bearer " + CREDENTIAL))
                .isInstanceOf(TsqApiException.class);
    }

    @Test
    void FR12_rejectsAnUnknownCredential() {
        when(gatewayDeviceRepository.findByCredentialHash(any())).thenReturn(Optional.empty());
        DeviceAuthenticatorImpl authenticator = new DeviceAuthenticatorImpl(gatewayDeviceRepository);

        assertThatThrownBy(() -> authenticator.authenticate("Device " + CREDENTIAL))
                .isInstanceOf(TsqApiException.class);
    }

    @Test
    void FR12_rejectsARevokedDevice() {
        // No production path revokes a device yet (DELETE /admin/v1/devices/{id} is M4) -- a real
        // GatewayDeviceEntity has no setter for revokedAt today, so this mocks the entity directly
        // to exercise DeviceAuthenticatorImpl's own filter condition in isolation, not entity
        // construction.
        GatewayDeviceEntity revokedDevice = mock(GatewayDeviceEntity.class);
        when(revokedDevice.isRevoked()).thenReturn(true);
        when(gatewayDeviceRepository.findByCredentialHash(HASH)).thenReturn(Optional.of(revokedDevice));
        DeviceAuthenticatorImpl authenticator = new DeviceAuthenticatorImpl(gatewayDeviceRepository);

        assertThatThrownBy(() -> authenticator.authenticate("Device " + CREDENTIAL))
                .isInstanceOf(TsqApiException.class);
    }
}
