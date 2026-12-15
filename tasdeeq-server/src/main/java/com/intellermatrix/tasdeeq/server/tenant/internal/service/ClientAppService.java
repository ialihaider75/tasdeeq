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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.List;
import java.util.Locale;

/** Business logic for registering and listing client apps; {@code controller} only delegates here. */
@Service
public class ClientAppService {

    private static final Logger LOG = LoggerFactory.getLogger(ClientAppService.class);

    private final ClientAppRepository clientAppRepository;
    private final IdGenerator idGenerator;
    private final Clock clock;

    public ClientAppService(ClientAppRepository clientAppRepository, IdGenerator idGenerator, Clock clock) {
        this.clientAppRepository = clientAppRepository;
        this.idGenerator = idGenerator;
        this.clock = clock;
    }

    public ClientAppResponse create(CreateClientAppRequest request) {
        String normalizedName = request.name().trim().toLowerCase(Locale.ROOT);
        ClientAppEntity entity = new ClientAppEntity(
                idGenerator.newId(IdPrefix.CLIENT_APP), normalizedName, request.displayName(),
                ClientAppStatus.ACTIVE, clock.instant());
        try {
            clientAppRepository.save(entity);
        } catch (DataIntegrityViolationException e) {
            LOG.warn("Rejected client app creation: name '{}' already exists", normalizedName);
            throw new TsqApiException(
                    HttpStatus.CONFLICT, ErrorCode.CLIENT_APP_NAME_TAKEN,
                    String.format("A client app named '%s' already exists", normalizedName));
        }
        LOG.info("Created client app {} ('{}')", entity.getId(), normalizedName);
        return ClientAppResponse.from(entity);
    }

    public List<ClientAppResponse> list() {
        return clientAppRepository.findAll().stream().map(ClientAppResponse::from).toList();
    }
}
