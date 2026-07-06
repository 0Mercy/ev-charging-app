package com.evcharging.app.controller;

import com.evcharging.app.config.AdminAuthContext;
import com.evcharging.app.domain.dto.*;
import com.evcharging.app.service.AdminTokenService;
import com.evcharging.app.service.AdminUserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin")
public class AdminAuthController {

    private final AdminUserService adminUserService;
    private final AdminTokenService adminTokenService;

    public AdminAuthController(AdminUserService adminUserService, AdminTokenService adminTokenService) {
        this.adminUserService = adminUserService;
        this.adminTokenService = adminTokenService;
    }

    @PostMapping("/login")
    public ApiResult<AdminLoginResponse> login(@RequestBody AdminLoginRequest request) {
        try {
            AdminProfile profile = adminUserService.login(request.getUsername(), request.getPassword());
            return ApiResult.ok(new AdminLoginResponse(
                    adminTokenService.createToken(profile),
                    adminTokenService.getTtlSeconds(),
                    profile
            ));
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }

    @GetMapping("/me")
    public ApiResult<AdminProfile> me(HttpServletRequest request) {
        return ApiResult.ok(AdminAuthContext.currentAdmin(request));
    }
}
