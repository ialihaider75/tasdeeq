package com.intellermatrix.tasdeeq.server.gateway.internal.controller;

import com.intellermatrix.tasdeeq.server.gateway.internal.dto.CreatePairingTokenRequest;
import com.intellermatrix.tasdeeq.server.gateway.internal.dto.CreatePairingTokenResponse;
import com.intellermatrix.tasdeeq.server.gateway.internal.service.PairingService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Admin-only (reuses {@code AdminApiKeyAuthFilter} under {@code /admin/v1/**}, zero new wiring). */
@RestController
@RequestMapping("/admin/v1/devices/pairing-tokens")
class PairingTokenController {

    private final PairingService pairingService;

    PairingTokenController(PairingService pairingService) {
        this.pairingService = pairingService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CreatePairingTokenResponse create(@RequestBody @Valid CreatePairingTokenRequest request) {
        return pairingService.createPairingToken(request.label());
    }
}
