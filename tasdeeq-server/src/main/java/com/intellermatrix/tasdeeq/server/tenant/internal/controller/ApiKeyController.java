package com.intellermatrix.tasdeeq.server.tenant.internal.controller;

import com.intellermatrix.tasdeeq.server.tenant.internal.dto.CreateApiKeyResponse;
import com.intellermatrix.tasdeeq.server.tenant.internal.service.ApiKeyService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/admin/v1")
class ApiKeyController {

    private final ApiKeyService apiKeyService;

    ApiKeyController(ApiKeyService apiKeyService) {
        this.apiKeyService = apiKeyService;
    }

    @PostMapping("/apps/{appId}/keys")
    @ResponseStatus(HttpStatus.CREATED)
    CreateApiKeyResponse create(@PathVariable String appId) {
        return apiKeyService.create(appId);
    }

    @DeleteMapping("/keys/{keyId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void revoke(@PathVariable String keyId) {
        apiKeyService.revoke(keyId);
    }
}
