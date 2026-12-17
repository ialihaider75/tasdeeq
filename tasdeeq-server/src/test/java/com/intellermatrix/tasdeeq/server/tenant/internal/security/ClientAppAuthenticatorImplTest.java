package com.intellermatrix.tasdeeq.server.tenant.internal.security;

import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import com.intellermatrix.tasdeeq.server.tenant.ResolvedClientApp;
import com.intellermatrix.tasdeeq.server.tenant.internal.entity.ApiKeyEntity;
import com.intellermatrix.tasdeeq.server.tenant.internal.entity.ClientAppEntity;
import com.intellermatrix.tasdeeq.server.tenant.internal.entity.ClientAppStatus;
import com.intellermatrix.tasdeeq.server.tenant.internal.repository.ApiKeyRepository;
import com.intellermatrix.tasdeeq.server.tenant.internal.repository.ClientAppRepository;
import com.intellermatrix.tasdeeq.server.tenant.internal.util.ApiKeyHashing;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
class ClientAppAuthenticatorImplTest {

    private static final String SECRET = "abcdefghijklmnop";
    private static final String RAW_KEY = "tsq_live_" + SECRET;
    // ApiKeyService (the real issuer) hashes only the secret, never the "tsq_live_" prefix --
    // the fixture must match that or this test would pass against a hash no real key ever has.
    private static final String HASH = ApiKeyHashing.sha256Hex(SECRET);

    @Mock
    private ApiKeyRepository apiKeyRepository;

    @Mock
    private ClientAppRepository clientAppRepository;

    private final Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);

    @Test
    void authenticatesAValidActiveKeyAndRecordsLastUsed() {
        ClientAppEntity clientApp = new ClientAppEntity("app_1", "acme", "Acme", ClientAppStatus.ACTIVE, Instant.now());
        ApiKeyEntity apiKey = new ApiKeyEntity("key_1", clientApp, "abcdefgh", HASH);
        when(apiKeyRepository.findByHash(HASH)).thenReturn(Optional.of(apiKey));
        when(clientAppRepository.findById("app_1")).thenReturn(Optional.of(clientApp));

        ClientAppAuthenticatorImpl authenticator =
                new ClientAppAuthenticatorImpl(apiKeyRepository, clientAppRepository, clock);

        ResolvedClientApp resolved = authenticator.authenticate("Bearer " + RAW_KEY);

        assertThat(resolved.clientAppId()).isEqualTo("app_1");
        assertThat(apiKey.getLastUsedAt()).isEqualTo(clock.instant());
        verify(apiKeyRepository).save(apiKey);
    }

    @Test
    void FR18_rejectsAMissingAuthorizationHeader() {
        ClientAppAuthenticatorImpl authenticator =
                new ClientAppAuthenticatorImpl(apiKeyRepository, clientAppRepository, clock);

        assertThatThrownBy(() -> authenticator.authenticate(null)).isInstanceOf(TsqApiException.class);
    }

    @Test
    void FR18_rejectsAMalformedBearerHeader() {
        ClientAppAuthenticatorImpl authenticator =
                new ClientAppAuthenticatorImpl(apiKeyRepository, clientAppRepository, clock);

        assertThatThrownBy(() -> authenticator.authenticate("not-a-bearer-token"))
                .isInstanceOf(TsqApiException.class);
    }

    @Test
    void FR18_rejectsAnUnknownKey() {
        when(apiKeyRepository.findByHash(any())).thenReturn(Optional.empty());
        ClientAppAuthenticatorImpl authenticator =
                new ClientAppAuthenticatorImpl(apiKeyRepository, clientAppRepository, clock);

        assertThatThrownBy(() -> authenticator.authenticate("Bearer " + RAW_KEY))
                .isInstanceOf(TsqApiException.class);
    }

    @Test
    void FR18_rejectsARevokedKey() {
        ClientAppEntity clientApp = new ClientAppEntity("app_1", "acme", "Acme", ClientAppStatus.ACTIVE, Instant.now());
        ApiKeyEntity apiKey = new ApiKeyEntity("key_1", clientApp, "abcdefgh", HASH);
        apiKey.setRevokedAt(Instant.now());
        when(apiKeyRepository.findByHash(HASH)).thenReturn(Optional.of(apiKey));

        ClientAppAuthenticatorImpl authenticator =
                new ClientAppAuthenticatorImpl(apiKeyRepository, clientAppRepository, clock);

        assertThatThrownBy(() -> authenticator.authenticate("Bearer " + RAW_KEY))
                .isInstanceOf(TsqApiException.class);
    }

    @Test
    void FR18_rejectsAKeyWhoseOwningAppIsInactive() {
        ClientAppEntity clientApp =
                new ClientAppEntity("app_1", "acme", "Acme", ClientAppStatus.INACTIVE, Instant.now());
        ApiKeyEntity apiKey = new ApiKeyEntity("key_1", clientApp, "abcdefgh", HASH);
        when(apiKeyRepository.findByHash(HASH)).thenReturn(Optional.of(apiKey));
        when(clientAppRepository.findById("app_1")).thenReturn(Optional.of(clientApp));

        ClientAppAuthenticatorImpl authenticator =
                new ClientAppAuthenticatorImpl(apiKeyRepository, clientAppRepository, clock);

        assertThatThrownBy(() -> authenticator.authenticate("Bearer " + RAW_KEY))
                .isInstanceOf(TsqApiException.class);
    }
}
