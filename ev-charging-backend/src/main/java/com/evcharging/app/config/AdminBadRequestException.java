package com.evcharging.app.config;

public class AdminBadRequestException extends RuntimeException {

    private final String errorCode;

    public AdminBadRequestException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
