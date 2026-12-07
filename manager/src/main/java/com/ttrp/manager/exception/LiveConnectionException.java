package com.ttrp.manager.exception;

import org.springframework.http.HttpStatus;

public class LiveConnectionException extends RuntimeException {

    private final HttpStatus status;

    public LiveConnectionException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
