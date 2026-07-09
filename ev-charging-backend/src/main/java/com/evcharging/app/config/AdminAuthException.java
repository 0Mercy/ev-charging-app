package com.evcharging.app.config;

public class AdminAuthException extends RuntimeException {

    private final String errorCode;

    public AdminAuthException(String message) {
        this(AdminErrorCode.ADMIN_AUTH_REQUIRED, message);
    }

    public AdminAuthException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
