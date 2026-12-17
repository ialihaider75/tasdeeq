package com.intellermatrix.tasdeeq.server.shared.web;

import com.intellermatrix.tasdeeq.server.shared.ErrorCode;
import com.intellermatrix.tasdeeq.server.shared.InvalidPhoneNumberException;
import com.intellermatrix.tasdeeq.server.shared.RateLimitedException;
import com.intellermatrix.tasdeeq.server.shared.TsqApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.stream.Collectors;

/**
 * Every error in the system — including authentication failures, per M1-design.md — is an RFC
 * 9457 problem detail carrying the stable {@code code} property, never a framework default body.
 * The catch-all {@link #handleUnexpected} is what makes that true for exceptions nobody
 * anticipated too, not just the ones this class names explicitly.
 */
@RestControllerAdvice
public class ProblemDetailExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ProblemDetailExceptionHandler.class);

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

    /** {@link InvalidPhoneNumberException} is a plain {@code RuntimeException}, not a {@link
     * TsqApiException} -- without this handler it falls through to {@link #handleUnexpected} and
     * a malformed {@code claimedNumber} becomes a {@code 500}, not the spec's {@code 400
     * invalid_number}. */
    @ExceptionHandler(InvalidPhoneNumberException.class)
    public ResponseEntity<ProblemDetail> handleInvalidPhoneNumber(InvalidPhoneNumberException e) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, e.getMessage());
        problemDetail.setProperty("code", ErrorCode.INVALID_NUMBER.code());
        return ResponseEntity.badRequest().body(problemDetail);
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidationFailure(MethodArgumentNotValidException e) {
        String detail = e.getBindingResult().getFieldErrors().stream()
                .map(error -> String.format("%s: %s", error.getField(), fieldMessage(error)))
                .collect(Collectors.joining("; "));
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detail);
        problemDetail.setProperty("code", ErrorCode.VALIDATION_FAILED.code());
        return ResponseEntity.badRequest().body(problemDetail);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> handleUnexpected(Exception e) {
        LOG.error("Unexpected exception", e);
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(
                HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred");
        problemDetail.setProperty("code", ErrorCode.INTERNAL_ERROR.code());
        return ResponseEntity.internalServerError().body(problemDetail);
    }

    private String fieldMessage(FieldError error) {
        return error.getDefaultMessage() != null ? error.getDefaultMessage() : "invalid value";
    }

    private ProblemDetail problemDetail(TsqApiException e) {
        ProblemDetail problemDetail = ProblemDetail.forStatusAndDetail(e.status(), e.getMessage());
        problemDetail.setProperty("code", e.code().code());
        return problemDetail;
    }
}
