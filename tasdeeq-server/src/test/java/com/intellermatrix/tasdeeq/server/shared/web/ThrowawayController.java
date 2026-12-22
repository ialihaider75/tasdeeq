package com.intellermatrix.tasdeeq.server.shared.web;

import com.intellermatrix.tasdeeq.server.shared.ErrorCode;
import com.intellermatrix.tasdeeq.server.shared.RateLimitedException;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import jakarta.validation.Valid;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

/**
 * Test-only controller probing {@link ProblemDetailExceptionHandler}'s mapping. {@code @Profile("!test")}
 * keeps it out of every full-context IT ({@code IntegrationTestSupport} always activates "test") so it
 * never leaks into the live {@code /v3/api-docs} document that {@code OpenApiContractIT} compares against
 * the committed {@code openapi.yaml} -- the {@code @WebMvcTest} slice above activates no profile, so it
 * still sees this bean.
 */
@RestController
@Profile("!test")
public class ThrowawayController {

    @GetMapping("/throwaway/invalid-number")
    public String invalidNumber() {
        throw new TsqApiException(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_NUMBER, "not a valid number");
    }

    @GetMapping("/throwaway/rate-limited")
    public String rateLimited() {
        throw new RateLimitedException(Duration.ofSeconds(30));
    }

    @PostMapping("/throwaway/validate")
    public String validate(@RequestBody @Valid ThrowawayValidatedRequest request) {
        return "ok";
    }

    @GetMapping("/throwaway/unexpected-error")
    public String unexpectedError() {
        throw new RuntimeException("boom - a detail that must never reach the caller");
    }
}
