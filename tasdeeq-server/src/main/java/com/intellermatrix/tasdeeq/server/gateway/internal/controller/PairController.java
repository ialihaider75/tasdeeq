package com.intellermatrix.tasdeeq.server.gateway.internal.controller;

import com.intellermatrix.tasdeeq.server.gateway.internal.dto.PairRequest;
import com.intellermatrix.tasdeeq.server.gateway.internal.dto.PairResponse;
import com.intellermatrix.tasdeeq.server.gateway.internal.service.PairingService;
import com.intellermatrix.tasdeeq.server.gateway.internal.util.GatewayPaths;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** No auth -- pairing is how a device first obtains the credential it would otherwise need. */
@RestController
@RequestMapping(GatewayPaths.PAIR)
class PairController {

    private final PairingService pairingService;

    PairController(PairingService pairingService) {
        this.pairingService = pairingService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    PairResponse pair(@RequestBody @Valid PairRequest request) {
        return pairingService.pair(request.token(), request.gatewayNumber(), request.appVersion(), request.androidVersion());
    }
}
