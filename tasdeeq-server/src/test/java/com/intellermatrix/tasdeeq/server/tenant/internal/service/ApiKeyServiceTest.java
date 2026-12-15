package com.intellermatrix.tasdeeq.server.tenant.internal.service;

import com.intellermatrix.tasdeeq.server.shared.ErrorCode;
import com.intellermatrix.tasdeeq.server.shared.IdGenerator;
import com.intellermatrix.tasdeeq.server.shared.IdPrefix;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import com.intellermatrix.tasdeeq.server.tenant.internal.dto.CreateApiKeyResponse;
import com.intellermatrix.tasdeeq.server.tenant.internal.entity.ApiKeyEntity;
import com.intellermatrix.tasdeeq.server.tenant.internal.entity.ClientAppEntity;
import com.intellermatrix.tasdeeq.server.tenant.internal.entity.ClientAppStatus;
import com.intellermatrix.tasdeeq.server.tenant.internal.repository.ApiKeyRepository;
import com.intellermatrix.tasdeeq.server.tenant.internal.repository.ClientAppRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApiKeyServiceTest {

    @Mock
    private ApiKeyRepository apiKeyRepository;

    @Mock
    private ClientAppRepository clientAppRepository;

    @Mock
    private IdGenerator idGenerator;

    private final Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    void createsAnApiKeyWithARandomSecretAndMatchingPrefix() {
        when(idGenerator.newId(IdPrefix.API_KEY)).thenReturn("key_1");
        when(clientAppRepository.getReferenceById("app_1"))
                .thenReturn(new ClientAppEntity("app_1", "acme", "Acme Co", ClientAppStatus.ACTIVE, clock.instant()));
        ApiKeyService service = new ApiKeyService(apiKeyRepository, clientAppRepository, idGenerator, clock);

        CreateApiKeyResponse response = service.create("app_1");

        assertThat(response.id()).isEqualTo("key_1");
        assertThat(response.key()).startsWith("tsq_live_" + response.prefix());
        verify(apiKeyRepository).save(any(ApiKeyEntity.class));
    }

    @Test
    void FR18_rejectsAnUnknownAppIdAsNotFound() {
        when(idGenerator.newId(IdPrefix.API_KEY)).thenReturn("key_1");
        when(clientAppRepository.getReferenceById("missing-app"))
                .thenReturn(new ClientAppEntity("missing-app", "x", "X", ClientAppStatus.ACTIVE, clock.instant()));
        when(apiKeyRepository.save(any(ApiKeyEntity.class)))
                .thenThrow(new DataIntegrityViolationException("FK violation"));
        ApiKeyService service = new ApiKeyService(apiKeyRepository, clientAppRepository, idGenerator, clock);

        assertThatThrownBy(() -> service.create("missing-app"))
                .isInstanceOf(TsqApiException.class)
                .satisfies(e -> {
                    TsqApiException tsqApiException = (TsqApiException) e;
                    assertThat(tsqApiException.status()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(tsqApiException.code()).isEqualTo(ErrorCode.NOT_FOUND);
                });
    }

    @Test
    void revokingAnExistingKeySetsRevokedAt() {
        ClientAppEntity clientApp =
                new ClientAppEntity("app_1", "acme", "Acme Co", ClientAppStatus.ACTIVE, clock.instant());
        ApiKeyEntity entity = new ApiKeyEntity("key_1", clientApp, "abcdefgh", "hash");
        when(apiKeyRepository.findById("key_1")).thenReturn(Optional.of(entity));
        ApiKeyService service = new ApiKeyService(apiKeyRepository, clientAppRepository, idGenerator, clock);

        service.revoke("key_1");

        assertThat(entity.getRevokedAt()).isEqualTo(clock.instant());
        verify(apiKeyRepository).save(entity);
    }

    @Test
    void revokingAnUnknownKeyIsANoOp() {
        when(apiKeyRepository.findById("missing")).thenReturn(Optional.empty());
        ApiKeyService service = new ApiKeyService(apiKeyRepository, clientAppRepository, idGenerator, clock);

        service.revoke("missing");

        verify(apiKeyRepository, never()).save(any());
    }
}
