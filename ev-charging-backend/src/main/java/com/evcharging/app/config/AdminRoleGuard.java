package com.evcharging.app.config;

import com.evcharging.app.domain.dto.AdminProfile;

import java.util.Set;

public final class AdminRoleGuard {

    private AdminRoleGuard() {
    }

    public static void require(AdminProfile profile, String... allowedRoles) {
        if (profile == null || !Set.of(allowedRoles).contains(profile.getRoleCode())) {
            throw new AdminPermissionException("管理员权限不足");
        }
    }
}
