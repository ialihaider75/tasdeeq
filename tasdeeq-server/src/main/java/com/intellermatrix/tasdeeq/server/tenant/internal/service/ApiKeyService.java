package com.intellermatrix.tasdeeq.server.tenant.internal.service;

import com.intellermatrix.tasdeeq.server.shared.ErrorCode;
import com.intellermatrix.tasdeeq.server.shared.IdGenerator;
import com.intellermatrix.tasdeeq.server.shared.IdPrefix;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import com.intellermatrix.tasdeeq.server.tenant.internal.dto.CreateApiKeyResponse;
import com.intellermatrix.tasdeeq.server.tenant.internal.entity.ApiKeyEntity;
import com.intellermatrix.tasdeeq.server.tenant.internal.entity.ClientAppEntity;
import com.intellermatrix.tasdeeq.server.tenant.internal.repository.ApiKeyRepository;
import com.intellermatrix.tasdeeq.server.tenant.internal.repository.ClientAppRepository;
import com.intellermatrix.tasdeeq.server.tenant.internal.util.ApiKeyHashing;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;

/** Business logic for issuing and revoking API keys; {@code controller} only delegates here. */
@Service
public class ApiKeyService {

    private static final Logger LOG = LoggerFactory.getLogger(ApiKeyService.class);

    private static final String KEY_PREFIX = "tsq_live_";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ApiKeyRepository apiKeyRepository;
    private final ClientAppRepository clientAppRepository;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public ApiKeyService(
            ApiKeyRepository apiKeyRepository, ClientAppRepository clientAppRepository,
            IdGenerator idGenerator, Clock clock) {
        this.apiKeyRepository = apiKeyRepository;
        this.clientAppRepository = clientAppRepository;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    public CreateApiKeyResponse create(String appId) {
        String secret = randomSecret();
        String prefix = secret.substring(0, 8);
        String hash = ApiKeyHashing.sha256Hex(secret);

        // A lazy reference, not a real SELECT: an invalid appId isn't caught here, only at
        // save() below, via the FK constraint on api_key.client_app_id.
        ClientAppEntity clientApp = clientAppRepository.getReferenceById(appId);
        ApiKeyEntity entity = new ApiKeyEntity(idGenerator.newId(IdPrefix.API_KEY), clientApp, prefix, hash);
        try {
            apiKeyRepository.save(entity);
        } catch (DataIntegrityViolationException e) {
            // api_key has no other constraint that could fail here (id is a fresh ULID, no
            // other unique columns), so this is always the FK violation on a missing client app.
            LOG.warn("Rejected API key creation: client app '{}' not found", appId);
            throw new TsqApiException(
                    HttpStatus.NOT_FOUND, ErrorCode.NOT_FOUND,
                    String.format("No client app with id '%s'", appId));
        }

        // Never log secret/prefix together with the full key string -- prefix alone is the
        // display-safe part (spec: shown again after creation), the raw secret never is.
        LOG.info("Issued API key {} (prefix {}) for client app {}", entity.getId(), prefix, appId);
        return new CreateApiKeyResponse(entity.getId(), String.format("%s%s", KEY_PREFIX, secret), prefix);
    }

    public void revoke(String keyId) {
        apiKeyRepository.findById(keyId).ifPresentOrElse(
                entity -> {
                    entity.setRevokedAt(clock.instant());
                    apiKeyRepository.save(entity);
                    LOG.info("Revoked API key {}", keyId);
                },
                () -> LOG.debug("Revoke requested for unknown API key {} (treated as a no-op)", keyId));
    }

    private String randomSecret() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
