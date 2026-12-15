package com.intellermatrix.tasdeeq.server.tenant.internal.service;

import com.intellermatrix.tasdeeq.server.shared.ErrorCode;
import com.intellermatrix.tasdeeq.server.shared.IdGenerator;
import com.intellermatrix.tasdeeq.server.shared.IdPrefix;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import com.intellermatrix.tasdeeq.server.tenant.internal.dto.ClientAppResponse;
import com.intellermatrix.tasdeeq.server.tenant.internal.dto.CreateClientAppRequest;
import com.intellermatrix.tasdeeq.server.tenant.internal.entity.ClientAppEntity;
import com.intellermatrix.tasdeeq.server.tenant.internal.entity.ClientAppStatus;
import com.intellermatrix.tasdeeq.server.tenant.internal.repository.ClientAppRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ClientAppServiceTest {

    @Mock
    private ClientAppRepository clientAppRepository;

    @Mock
    private IdGenerator idGenerator;

    private final Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    void createsAClientAppAndReturnsItsResponse() {
        when(idGenerator.newId(IdPrefix.CLIENT_APP)).thenReturn("app_1");
        ClientAppService service = new ClientAppService(clientAppRepository, idGenerator, clock);

        ClientAppResponse response = service.create(new CreateClientAppRequest("acme", "Acme Co"));

        assertThat(response.id()).isEqualTo("app_1");
        assertThat(response.name()).isEqualTo("acme");
        assertThat(response.displayName()).isEqualTo("Acme Co");
        assertThat(response.status()).isEqualTo("ACTIVE");
        assertThat(response.createdAt()).isEqualTo(clock.instant());
        verify(clientAppRepository).save(any(ClientAppEntity.class));
    }

    @Test
    void normalizesNameByTrimmingAndLowercasingBeforeStoring() {
        when(idGenerator.newId(IdPrefix.CLIENT_APP)).thenReturn("app_1");
        ClientAppService service = new ClientAppService(clientAppRepository, idGenerator, clock);

        ClientAppResponse response = service.create(new CreateClientAppRequest("  ACME  ", "Acme Co"));

        assertThat(response.name()).isEqualTo("acme");
        ArgumentCaptor<ClientAppEntity> captor = ArgumentCaptor.forClass(ClientAppEntity.class);
        verify(clientAppRepository).save(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("acme");
    }

    @Test
    void FR18_rejectsADuplicateNameAsAConflict() {
        when(idGenerator.newId(IdPrefix.CLIENT_APP)).thenReturn("app_1");
        when(clientAppRepository.save(any(ClientAppEntity.class))).thenThrow(new DataIntegrityViolationException("duplicate key"));
        ClientAppService service = new ClientAppService(clientAppRepository, idGenerator, clock);

        assertThatThrownBy(() -> service.create(new CreateClientAppRequest("acme", "Acme Co")))
                .isInstanceOf(TsqApiException.class)
                .satisfies(e -> {
                    TsqApiException tsqApiException = (TsqApiException) e;
                    assertThat(tsqApiException.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(tsqApiException.code()).isEqualTo(ErrorCode.CLIENT_APP_NAME_TAKEN);
                });
    }

    @Test
    void listsEveryStoredClientApp() {
        ClientAppEntity entity = new ClientAppEntity("app_1", "acme", "Acme Co", ClientAppStatus.ACTIVE, clock.instant());
        when(clientAppRepository.findAll()).thenReturn(List.of(entity));
        ClientAppService service = new ClientAppService(clientAppRepository, idGenerator, clock);

        List<ClientAppResponse> responses = service.list();

        assertThat(responses).hasSize(1);
        assertThat(responses.get(0).id()).isEqualTo("app_1");
    }
}
