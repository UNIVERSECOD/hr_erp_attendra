package com.abv.hrerpisapi.exception;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

public class DeviceEnrollmentException extends ResponseStatusException {
    public DeviceEnrollmentException(String message) {
        super(HttpStatus.BAD_GATEWAY, message);
    }
}
