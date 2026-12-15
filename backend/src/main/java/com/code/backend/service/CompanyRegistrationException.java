package com.code.backend.service;

import org.springframework.http.HttpStatus;

public class CompanyRegistrationException extends RuntimeException {

    private final HttpStatus status;

    public CompanyRegistrationException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public HttpStatus getStatus() {
        return status;
    }
}
