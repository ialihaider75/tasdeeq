package com.intellermatrix.tasdeeq.server.gateway.internal.service;

import com.intellermatrix.tasdeeq.server.gateway.internal.dto.CreatePairingTokenResponse;
import com.intellermatrix.tasdeeq.server.gateway.internal.dto.PairResponse;
import com.intellermatrix.tasdeeq.server.gateway.internal.entity.DevicePairingTokenEntity;
import com.intellermatrix.tasdeeq.server.gateway.internal.entity.GatewayDeviceEntity;
import com.intellermatrix.tasdeeq.server.gateway.internal.repository.DevicePairingTokenRepository;
import com.intellermatrix.tasdeeq.server.gateway.internal.repository.GatewayDeviceRepository;
import com.intellermatrix.tasdeeq.server.shared.ErrorCode;
import com.intellermatrix.tasdeeq.server.shared.IdGenerator;
import com.intellermatrix.tasdeeq.server.shared.IdPrefix;
import com.intellermatrix.tasdeeq.server.shared.Sha256Hashing;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PairingServiceTest {

    @Mock
    private DevicePairingTokenRepository pairingTokenRepository;

    @Mock
    private GatewayDeviceRepository gatewayDeviceRepository;

    @Mock
    private IdGenerator idGenerator;

    private final Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    void FR12_createsAPairingTokenHashedForStorageAndReturnedOnceInThePlain() {
        PairingService service = new PairingService(pairingTokenRepository, gatewayDeviceRepository, idGenerator, clock);

        CreatePairingTokenResponse response = service.createPairingToken("pixel-1");

        ArgumentCaptor<DevicePairingTokenEntity> captor = ArgumentCaptor.forClass(DevicePairingTokenEntity.class);
        verify(pairingTokenRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getLabel()).isEqualTo("pixel-1");
        assertThat(captor.getValue().getTokenHash()).isEqualTo(Sha256Hashing.sha256Hex(response.token()));
    }

    @Test
    void FR12_rejectsCreatingAPairingTokenForAnAlreadyPendingLabel() {
        when(pairingTokenRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("dup"));
        PairingService service = new PairingService(pairingTokenRepository, gatewayDeviceRepository, idGenerator, clock);

        assertThatThrownBy(() -> service.createPairingToken("pixel-1"))
                .isInstanceOf(TsqApiException.class)
                .satisfies(e -> {
                    TsqApiException ex = (TsqApiException) e;
                    assertThat(ex.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.code()).isEqualTo(ErrorCode.DEVICE_LABEL_TAKEN);
                });
    }

    @Test
    void FR12_pairsAnUnusedTokenAndBuildsTheDeviceFromItsLabel() {
        DevicePairingTokenEntity pairingToken = new DevicePairingTokenEntity(
                Sha256Hashing.sha256Hex("raw-token"), "pixel-1", clock.instant());
        when(pairingTokenRepository.findByTokenHashForUpdate(Sha256Hashing.sha256Hex("raw-token")))
                .thenReturn(Optional.of(pairingToken));
        when(idGenerator.newId(IdPrefix.DEVICE)).thenReturn("dev_1");
        PairingService service = new PairingService(pairingTokenRepository, gatewayDeviceRepository, idGenerator, clock);

        PairResponse response = service.pair("raw-token", "03211234567", "1.0", "14");

        assertThat(response.deviceId()).isEqualTo("dev_1");
        assertThat(response.credential()).isNotBlank();
        assertThat(pairingToken.getUsedAt()).isEqualTo(clock.instant());

        ArgumentCaptor<GatewayDeviceEntity> captor = ArgumentCaptor.forClass(GatewayDeviceEntity.class);
        verify(gatewayDeviceRepository).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getLabel()).isEqualTo("pixel-1");
        assertThat(captor.getValue().getGatewayNumber()).isEqualTo("+923211234567");
        assertThat(captor.getValue().getAppVersion()).isEqualTo("1.0");
    }

    @Test
    void FR12_rejectsAnUnknownToken() {
        when(pairingTokenRepository.findByTokenHashForUpdate(any())).thenReturn(Optional.empty());
        PairingService service = new PairingService(pairingTokenRepository, gatewayDeviceRepository, idGenerator, clock);

        assertThatThrownBy(() -> service.pair("does-not-exist", "03211234567", null, null))
                .isInstanceOf(TsqApiException.class)
                .satisfies(e -> {
                    TsqApiException ex = (TsqApiException) e;
                    assertThat(ex.status()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ex.code()).isEqualTo(ErrorCode.PAIRING_TOKEN_INVALID);
                });
    }

    @Test
    void FR12_rejectsAnAlreadyUsedToken() {
        DevicePairingTokenEntity usedToken = new DevicePairingTokenEntity(
                Sha256Hashing.sha256Hex("raw-token"), "pixel-1", clock.instant());
        usedToken.setUsedAt(clock.instant());
        when(pairingTokenRepository.findByTokenHashForUpdate(Sha256Hashing.sha256Hex("raw-token")))
                .thenReturn(Optional.of(usedToken));
        PairingService service = new PairingService(pairingTokenRepository, gatewayDeviceRepository, idGenerator, clock);

        assertThatThrownBy(() -> service.pair("raw-token", "03211234567", null, null))
                .isInstanceOf(TsqApiException.class)
                .satisfies(e -> assertThat(((TsqApiException) e).code()).isEqualTo(ErrorCode.PAIRING_TOKEN_INVALID));
    }

    @Test
    void FR12_rejectsPairingWhenAnExistingDeviceAlreadyHoldsTheTokensLabel() {
        DevicePairingTokenEntity pairingToken = new DevicePairingTokenEntity(
                Sha256Hashing.sha256Hex("raw-token"), "pixel-1", clock.instant());
        when(pairingTokenRepository.findByTokenHashForUpdate(Sha256Hashing.sha256Hex("raw-token")))
                .thenReturn(Optional.of(pairingToken));
        when(idGenerator.newId(IdPrefix.DEVICE)).thenReturn("dev_1");
        when(gatewayDeviceRepository.saveAndFlush(any()))
                .thenThrow(constraintViolation("uq_gateway_device_label"));
        PairingService service = new PairingService(pairingTokenRepository, gatewayDeviceRepository, idGenerator, clock);

        assertThatThrownBy(() -> service.pair("raw-token", "03211234567", null, null))
                .isInstanceOf(TsqApiException.class)
                .satisfies(e -> {
                    TsqApiException ex = (TsqApiException) e;
                    assertThat(ex.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.code()).isEqualTo(ErrorCode.DEVICE_LABEL_TAKEN);
                });
    }

    @Test
    void FR12_rejectsPairingWhenAnotherDeviceAlreadyHoldsTheSameGatewayNumber() {
        // Two physical SIMs can never share one real MSISDN -- gateway_device.gateway_number is
        // UNIQUE, and a collision must be reported as gateway_number_taken, not mistaken for the
        // unrelated label-uniqueness constraint that throws the same exception type.
        DevicePairingTokenEntity pairingToken = new DevicePairingTokenEntity(
                Sha256Hashing.sha256Hex("raw-token"), "pixel-1", clock.instant());
        when(pairingTokenRepository.findByTokenHashForUpdate(Sha256Hashing.sha256Hex("raw-token")))
                .thenReturn(Optional.of(pairingToken));
        when(idGenerator.newId(IdPrefix.DEVICE)).thenReturn("dev_1");
        when(gatewayDeviceRepository.saveAndFlush(any()))
                .thenThrow(constraintViolation("uq_gateway_device_gateway_number"));
        PairingService service = new PairingService(pairingTokenRepository, gatewayDeviceRepository, idGenerator, clock);

        assertThatThrownBy(() -> service.pair("raw-token", "03211234567", null, null))
                .isInstanceOf(TsqApiException.class)
                .satisfies(e -> {
                    TsqApiException ex = (TsqApiException) e;
                    assertThat(ex.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.code()).isEqualTo(ErrorCode.GATEWAY_NUMBER_TAKEN);
                });
    }

    private static DataIntegrityViolationException constraintViolation(String constraintName) {
        ConstraintViolationException cause =
                new ConstraintViolationException("duplicate key", new SQLException("duplicate key"), constraintName);
        return new DataIntegrityViolationException("duplicate key", cause);
    }
}
