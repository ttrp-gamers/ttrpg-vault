package com.ttrp.manager.exception;


import org.springframework.http.HttpStatus;

public class LiveConnectionInviteException extends RuntimeException {

    private final HttpStatus status;

    public LiveConnectionInviteException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
