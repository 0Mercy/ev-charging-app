package com.evcharging.app.config;

public class AdminPermissionException extends RuntimeException {

    private final String errorCode;

    public AdminPermissionException(String message) {
        this(AdminErrorCode.ADMIN_PERMISSION_DENIED, message);
    }

    public AdminPermissionException(String errorCode, String message) {
        super(message);
        this.errorCode = errorCode;
    }

    public String getErrorCode() {
        return errorCode;
    }
}
