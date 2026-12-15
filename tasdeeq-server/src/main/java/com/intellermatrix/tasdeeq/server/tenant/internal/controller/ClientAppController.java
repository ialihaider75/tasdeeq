package com.intellermatrix.tasdeeq.server.tenant.internal.controller;

import com.intellermatrix.tasdeeq.server.tenant.internal.dto.ClientAppResponse;
import com.intellermatrix.tasdeeq.server.tenant.internal.dto.CreateClientAppRequest;
import com.intellermatrix.tasdeeq.server.tenant.internal.service.ClientAppService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/admin/v1/apps")
class ClientAppController {

    private final ClientAppService clientAppService;

    ClientAppController(ClientAppService clientAppService) {
        this.clientAppService = clientAppService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ClientAppResponse create(@RequestBody @Valid CreateClientAppRequest request) {
        return clientAppService.create(request);
    }

    @GetMapping
    List<ClientAppResponse> list() {
        return clientAppService.list();
    }
}
