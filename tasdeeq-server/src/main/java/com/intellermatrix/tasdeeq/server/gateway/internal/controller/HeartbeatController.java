package com.intellermatrix.tasdeeq.server.gateway.internal.controller;

import com.intellermatrix.tasdeeq.server.gateway.ResolvedDevice;
import com.intellermatrix.tasdeeq.server.gateway.internal.dto.HeartbeatRequest;
import com.intellermatrix.tasdeeq.server.gateway.internal.dto.HeartbeatResponse;
import com.intellermatrix.tasdeeq.server.gateway.internal.service.HeartbeatService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/gateway/v1/heartbeat")
class HeartbeatController {

    private final HeartbeatService heartbeatService;

    HeartbeatController(HeartbeatService heartbeatService) {
        this.heartbeatService = heartbeatService;
    }

    @PostMapping
    HeartbeatResponse heartbeat(@AuthenticationPrincipal ResolvedDevice principal, @RequestBody @Valid HeartbeatRequest request) {
        return new HeartbeatResponse(heartbeatService.recordHeartbeat(
                principal.deviceId(), request.appVersion(), request.battery(), request.networkType(),
                request.signalLevel(), request.queueDepth()));
    }
}
