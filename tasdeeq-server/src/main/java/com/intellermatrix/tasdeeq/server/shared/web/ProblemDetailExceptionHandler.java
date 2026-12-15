package com.intellermatrix.tasdeeq.server.shared.web;

import com.intellermatrix.tasdeeq.server.shared.RateLimitedException;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Every error in the system — including authentication failures, per M1-design.md — is an RFC
 * 9457 problem detail carrying the stable {@code code} property, never a framework default body.
 */
@RestControllerAdvice
public class ProblemDetailExceptionHandler {

    @ExceptionHandler(RateLimitedException.class)
    public ResponseEntity<ProblemDetail> handleRateLimited(RateLimitedException e) {
        ProblemDetail body = problemDetail(e);
        return ResponseEntity.status(e.status())
                .header(HttpHeaders.RETRY_AFTER, String.valueOf(e.retryAfter().toSeconds()))
                .body(body);
    }

    @ExceptionHandler(TsqApiException.class)
    public ResponseEntity<ProblemDetail> handleTsqApiException(TsqApiException e) {
        return ResponseEntity.status(e.status()).body(problemDetail(e));
    }

    private ProblemDetail problemDetail(TsqApiException e) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(e.status(), e.getMessage());
        problemDetail.setProperty("code", e.code().code());
        return problemDetail;
    }
}
