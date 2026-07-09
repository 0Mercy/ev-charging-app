package com.evcharging.app.domain.dto;

import lombok.Data;

@Data
public class ApiResult<T> {

    private int code;
    private String errorCode;
    private String message;
    private T data;

    private ApiResult(int code, String errorCode, String message, T data) {
        this.code = code;
        this.errorCode = errorCode;
        this.message = message;
        this.data = data;
    }

    public static <T> ApiResult<T> ok(T data) {
        return new ApiResult<>(200, null, "success", data);
    }

    public static <T> ApiResult<T> ok() {
        return new ApiResult<>(200, null, "success", null);
    }

    public static <T> ApiResult<T> fail(String message) {
        return new ApiResult<>(400, null, message, null);
    }

    public static <T> ApiResult<T> fail(int code, String message) {
        return new ApiResult<>(code, null, message, null);
    }

    public static <T> ApiResult<T> fail(int code, String errorCode, String message) {
        return new ApiResult<>(code, errorCode, message, null);
    }
}
