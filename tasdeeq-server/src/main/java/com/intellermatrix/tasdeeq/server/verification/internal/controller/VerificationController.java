package com.intellermatrix.tasdeeq.server.verification.internal.controller;

import com.intellermatrix.tasdeeq.server.tenant.ResolvedClientApp;
import com.intellermatrix.tasdeeq.server.verification.internal.dto.CreateVerificationRequest;
import com.intellermatrix.tasdeeq.server.verification.internal.dto.VerificationResponse;
import com.intellermatrix.tasdeeq.server.verification.internal.service.RateLimitedVerificationCreator;
import com.intellermatrix.tasdeeq.server.verification.internal.service.VerificationService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The integrator-facing surface (spec §8.7); each handler only extracts the request, calls one
 * service method, and returns the result -- no repository calls, entity construction, or
 * business logic here (CLAUDE.md's controller-thinness rule). */
@RestController
@RequestMapping("/v1/verifications")
class VerificationController {

    private final VerificationService verificationService;
    private final RateLimitedVerificationCreator verificationCreator;

    VerificationController(VerificationService verificationService, RateLimitedVerificationCreator verificationCreator) {
        this.verificationService = verificationService;
        this.verificationCreator = verificationCreator;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    VerificationResponse create(
            @AuthenticationPrincipal ResolvedClientApp principal,
            @RequestBody @Valid CreateVerificationRequest request,
            HttpServletRequest httpRequest) {
        return VerificationResponse.from(
                verificationCreator.create(principal.clientAppId(), request.toCommand(), httpRequest.getRemoteAddr()));
    }

    @GetMapping("/{id}")
    VerificationResponse get(@AuthenticationPrincipal ResolvedClientApp principal, @PathVariable String id) {
        return VerificationResponse.from(verificationService.get(principal.clientAppId(), id));
    }

    @PostMapping("/{id}/cancel")
    VerificationResponse cancel(@AuthenticationPrincipal ResolvedClientApp principal, @PathVariable String id) {
        return VerificationResponse.from(verificationService.cancel(principal.clientAppId(), id));
    }
}
