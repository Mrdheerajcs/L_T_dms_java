package com.dmsBackend.exception;

import org.springframework.http.HttpStatus;

/** Small exception that carries the HTTP status to send back. */
public class DisposalException extends RuntimeException {
    private final HttpStatus status;

    public DisposalException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
