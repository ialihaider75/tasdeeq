package com.intellermatrix.tasdeeq.server.shared;

import org.springframework.http.HttpStatus;

public class TsqApiException extends RuntimeException {

    private final HttpStatus status;
    private final ErrorCode code;

    public TsqApiException(HttpStatus status, ErrorCode code, String detail) {
        super(detail);
        this.status = status;
        this.code = code;
    }

    public HttpStatus status() {
        return status;
    }

    public ErrorCode code() {
        return code;
    }
}
