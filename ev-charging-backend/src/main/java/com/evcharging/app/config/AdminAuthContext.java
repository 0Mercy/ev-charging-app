package com.evcharging.app.config;

import com.evcharging.app.domain.dto.AdminProfile;
import jakarta.servlet.http.HttpServletRequest;

public final class AdminAuthContext {

    public static final String CURRENT_ADMIN = "CURRENT_ADMIN";

    private AdminAuthContext() {
    }

    public static AdminProfile currentAdmin(HttpServletRequest request) {
        Object value = request.getAttribute(CURRENT_ADMIN);
        if (value instanceof AdminProfile profile) {
            return profile;
        }
        throw new AdminAuthException("管理员未登录或登录状态已失效");
    }
}
