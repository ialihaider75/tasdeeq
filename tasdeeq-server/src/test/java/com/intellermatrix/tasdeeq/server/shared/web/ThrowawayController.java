package com.intellermatrix.tasdeeq.server.shared.web;

import com.intellermatrix.tasdeeq.server.shared.ErrorCode;
import com.intellermatrix.tasdeeq.server.shared.RateLimitedException;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

/** Test-only controller probing {@link ProblemDetailExceptionHandler}'s mapping. */
@RestController
public class ThrowawayController {

    @GetMapping("/throwaway/invalid-number")
    public String invalidNumber() {
        throw new TsqApiException(HttpStatus.BAD_REQUEST, ErrorCode.INVALID_NUMBER, "not a valid number");
    }

    @GetMapping("/throwaway/rate-limited")
    public String rateLimited() {
        throw new RateLimitedException(Duration.ofSeconds(30));
    }
}
