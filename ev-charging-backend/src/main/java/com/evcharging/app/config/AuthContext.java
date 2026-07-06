package com.evcharging.app.config;

import jakarta.servlet.http.HttpServletRequest;

public final class AuthContext {

    public static final String CURRENT_USER_ID = "CURRENT_USER_ID";

    private AuthContext() {
    }

    public static Long currentUserId(HttpServletRequest request) {
        Object value = request.getAttribute(CURRENT_USER_ID);
        if (value instanceof Long userId) {
            return userId;
        }
        throw new RuntimeException("未登录或登录状态已失效");
    }
}
