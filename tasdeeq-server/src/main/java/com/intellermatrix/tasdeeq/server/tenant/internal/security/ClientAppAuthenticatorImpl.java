package com.intellermatrix.tasdeeq.server.tenant.internal.security;

import com.intellermatrix.tasdeeq.server.shared.ErrorCode;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import com.intellermatrix.tasdeeq.server.tenant.ClientAppAuthenticator;
import com.intellermatrix.tasdeeq.server.tenant.ResolvedClientApp;
import com.intellermatrix.tasdeeq.server.tenant.internal.entity.ApiKeyEntity;
import com.intellermatrix.tasdeeq.server.tenant.internal.entity.ClientAppEntity;
import com.intellermatrix.tasdeeq.server.tenant.internal.entity.ClientAppStatus;
import com.intellermatrix.tasdeeq.server.tenant.internal.repository.ApiKeyRepository;
import com.intellermatrix.tasdeeq.server.tenant.internal.repository.ClientAppRepository;
import com.intellermatrix.tasdeeq.server.tenant.internal.util.ApiKeyHashing;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Optional;

@Component
class ClientAppAuthenticatorImpl implements ClientAppAuthenticator {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final String KEY_PREFIX = "tsq_live_";

    private final ApiKeyRepository apiKeyRepository;
    private final ClientAppRepository clientAppRepository;
    private final Clock clock;

    ClientAppAuthenticatorImpl(ApiKeyRepository apiKeyRepository, ClientAppRepository clientAppRepository, Clock clock) {
        this.apiKeyRepository = apiKeyRepository;
        this.clientAppRepository = clientAppRepository;
        this.clock = clock;
    }

    @Override
    public ResolvedClientApp authenticate(String bearerToken) {
        String key = extractKey(bearerToken);

        ApiKeyEntity apiKey = apiKeyRepository.findByHash(ApiKeyHashing.sha256Hex(key))
                .filter(k -> !k.isRevoked())
                .orElseThrow(this::unauthorized);

        ClientAppEntity clientApp = clientAppRepository.findById(apiKey.getClientAppId())
                .filter(app -> app.getStatus() == ClientAppStatus.ACTIVE)
                .orElseThrow(this::unauthorized);

        apiKey.setLastUsedAt(clock.instant());
        apiKeyRepository.save(apiKey);

        return new ResolvedClientApp(clientApp.getId());
    }

    private String extractKey(String bearerToken) {
        if (bearerToken == null || !bearerToken.startsWith(BEARER_PREFIX)) {
            throw unauthorized();
        }
        String key = bearerToken.substring(BEARER_PREFIX.length()).trim();
        if (!key.startsWith(KEY_PREFIX) || key.length() <= KEY_PREFIX.length()) {
            throw unauthorized();
        }
        return key;
    }

    private TsqApiException unauthorized() {
        return new TsqApiException(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED, "Invalid or missing API key");
    }
}
