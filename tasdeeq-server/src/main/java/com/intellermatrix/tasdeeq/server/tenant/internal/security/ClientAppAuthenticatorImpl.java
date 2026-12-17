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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.Optional;

@Component
class ClientAppAuthenticatorImpl implements ClientAppAuthenticator {

    private static final Logger LOG = LoggerFactory.getLogger(ClientAppAuthenticatorImpl.class);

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
        // ApiKeyService hashes only the secret portion at issuance, not the "tsq_live_" prefix --
        // strip it here too, or a legitimately issued key never matches its own stored hash.
        String secret = extractKey(bearerToken).substring(KEY_PREFIX.length());

        ApiKeyEntity apiKey = apiKeyRepository.findByHash(ApiKeyHashing.sha256Hex(secret))
                .filter(k -> !k.isRevoked())
                .orElseThrow(() -> unauthorized("unknown or revoked API key"));

        ClientAppEntity clientApp = clientAppRepository.findById(apiKey.getClientAppId())
                .filter(app -> app.getStatus() == ClientAppStatus.ACTIVE)
                .orElseThrow(() -> unauthorized("owning client app is not active"));

        apiKey.setLastUsedAt(clock.instant());
        apiKeyRepository.save(apiKey);

        LOG.debug("Authenticated client app {} via API key {}", clientApp.getId(), apiKey.getId());
        return new ResolvedClientApp(clientApp.getId());
    }

    private String extractKey(String bearerToken) {
        if (bearerToken == null || !bearerToken.startsWith(BEARER_PREFIX)) {
            throw unauthorized("missing or malformed Authorization header");
        }
        String key = bearerToken.substring(BEARER_PREFIX.length()).trim();
        if (!key.startsWith(KEY_PREFIX) || key.length() <= KEY_PREFIX.length()) {
            throw unauthorized("malformed API key");
        }
        return key;
    }

    private TsqApiException unauthorized(String reason) {
        // Logs only the reason, never the header/key itself -- it's either the caller's real
        // secret or a guess at one, and neither belongs in a log file.
        LOG.warn("Rejected API key authentication: {}", reason);
        return new TsqApiException(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHORIZED, "Invalid or missing API key");
    }
}
