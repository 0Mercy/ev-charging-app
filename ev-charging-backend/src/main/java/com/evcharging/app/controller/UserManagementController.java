package com.evcharging.app.controller;

import com.evcharging.app.config.AdminAuthContext;
import com.evcharging.app.config.AdminRoleGuard;
import com.evcharging.app.domain.dto.*;
import com.evcharging.app.domain.entity.AdminUser;
import com.evcharging.app.domain.entity.User;
import com.evcharging.app.repository.UserRepository;
import com.evcharging.app.service.AdminAuditService;
import com.evcharging.app.service.AdminUserService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/user")
public class UserManagementController {

    private final UserRepository userRepository;
    private final AdminUserService adminUserService;
    private final AdminAuditService adminAuditService;

    public UserManagementController(UserRepository userRepository,
                                    AdminUserService adminUserService,
                                    AdminAuditService adminAuditService) {
        this.userRepository = userRepository;
        this.adminUserService = adminUserService;
        this.adminAuditService = adminAuditService;
    }

    @GetMapping("/list")
    public ApiResult<Map<String, Object>> getUserList(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Integer status) {
        Page<User> userPage = status != null
                ? userRepository.findByStatus(status, org.springframework.data.domain.PageRequest.of(page, size, org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "createTime")))
                : userRepository.findAll(org.springframework.data.domain.PageRequest.of(page, size, org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "createTime")));

        Map<String, Object> result = new HashMap<>();
        result.put("users", userPage.getContent());
        result.put("total", userPage.getTotalElements());
        result.put("page", page);
        result.put("size", size);
        return ApiResult.ok(result);
    }

    @GetMapping("/{userId}")
    public ApiResult<User> getUserDetail(@PathVariable Long userId) {
        return userRepository.findById(userId)
                .map(ApiResult::ok)
                .orElse(ApiResult.fail("用户不存在"));
    }

    @PostMapping("/{userId}/ban")
    public ApiResult<String> banUser(@PathVariable Long userId,
                                     @RequestBody Map<String, Boolean> request,
                                     HttpServletRequest httpRequest) {
        Boolean banned = request.get("banned");
        if (banned == null) {
            return ApiResult.fail("缺少参数: banned");
        }

        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            return ApiResult.fail("用户不存在");
        }

        user.setStatus(banned ? 1 : 0);
        userRepository.save(user);
        adminAuditService.log(
                AdminAuthContext.currentAdmin(httpRequest),
                banned ? "BAN_USER" : "UNBAN_USER",
                "USER",
                String.valueOf(userId),
                Map.of("status", user.getStatus()),
                httpRequest.getRemoteAddr()
        );
        return ApiResult.ok(banned ? "用户已封禁" : "用户已解封");
    }

    @PostMapping("/{userId}/adjust-balance")
    public ApiResult<String> adjustBalance(@PathVariable Long userId,
                                           @RequestBody Map<String, Object> request,
                                           HttpServletRequest httpRequest) {
        Object amountObj = request.get("amount");
        String reason = (String) request.get("reason");
        if (amountObj == null) {
            return ApiResult.fail("缺少参数: amount");
        }

        BigDecimal amount;
        try {
            amount = new BigDecimal(amountObj.toString());
        } catch (Exception e) {
            return ApiResult.fail("金额格式错误");
        }

        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            return ApiResult.fail("用户不存在");
        }

        BigDecimal newBalance = user.getBalance().add(amount);
        if (newBalance.compareTo(BigDecimal.ZERO) < 0) {
            return ApiResult.fail("调整后余额不能为负");
        }

        user.setBalance(newBalance);
        userRepository.save(user);
        adminAuditService.log(
                AdminAuthContext.currentAdmin(httpRequest),
                "ADJUST_USER_BALANCE",
                "USER",
                String.valueOf(userId),
                Map.of("amount", amount, "reason", reason == null ? "" : reason, "balance", newBalance),
                httpRequest.getRemoteAddr()
        );

        String msg = amount.compareTo(BigDecimal.ZERO) > 0
                ? "已充值 ¥" + amount + " 元"
                : "已扣减 ¥" + amount.abs() + " 元";
        if (reason != null && !reason.isEmpty()) {
            msg += "，原因: " + reason;
        }
        return ApiResult.ok(msg);
    }

    @GetMapping("/{userId}/recharge-history")
    public ApiResult<List<Object>> getRechargeHistory(@PathVariable Long userId) {
        return ApiResult.ok(List.of());
    }

    @GetMapping("/admin-accounts")
    public ApiResult<Map<String, Object>> listAdminAccounts(@RequestParam(defaultValue = "0") int page,
                                                            @RequestParam(defaultValue = "20") int size) {
        Page<AdminUser> result = adminUserService.listAdmins(page, size);
        return ApiResult.ok(Map.of(
                "admins", result.getContent(),
                "total", result.getTotalElements(),
                "page", page,
                "size", size
        ));
    }

    @PostMapping("/admin-accounts")
    public ApiResult<AdminUser> createAdminAccount(@RequestBody AdminCreateRequest request,
                                                   HttpServletRequest httpRequest) {
        try {
            AdminRoleGuard.require(AdminAuthContext.currentAdmin(httpRequest), "SUPER_ADMIN");
            AdminUser adminUser = adminUserService.createAdmin(request);
            adminAuditService.log(
                    AdminAuthContext.currentAdmin(httpRequest),
                    "CREATE_ADMIN",
                    "ADMIN",
                    String.valueOf(adminUser.getId()),
                    Map.of("username", adminUser.getUsername(), "roleCode", adminUser.getRoleCode()),
                    httpRequest.getRemoteAddr()
            );
            return ApiResult.ok(adminUser);
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }

    @PostMapping("/admin-accounts/{adminId}/status")
    public ApiResult<AdminUser> updateAdminStatus(@PathVariable Long adminId,
                                                  @RequestBody Map<String, Integer> request,
                                                  HttpServletRequest httpRequest) {
        try {
            AdminRoleGuard.require(AdminAuthContext.currentAdmin(httpRequest), "SUPER_ADMIN");
            Integer status = request.get("status");
            AdminUser adminUser = adminUserService.updateStatus(adminId, status);
            adminAuditService.log(
                    AdminAuthContext.currentAdmin(httpRequest),
                    "UPDATE_ADMIN_STATUS",
                    "ADMIN",
                    String.valueOf(adminId),
                    Map.of("status", status),
                    httpRequest.getRemoteAddr()
            );
            return ApiResult.ok(adminUser);
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }

    @PostMapping("/admin-accounts/{adminId}/reset-password")
    public ApiResult<String> resetAdminPassword(@PathVariable Long adminId,
                                                @RequestBody AdminPasswordResetRequest request,
                                                HttpServletRequest httpRequest) {
        try {
            AdminRoleGuard.require(AdminAuthContext.currentAdmin(httpRequest), "SUPER_ADMIN");
            adminUserService.resetPassword(adminId, request.getNewPassword());
            adminAuditService.log(
                    AdminAuthContext.currentAdmin(httpRequest),
                    "RESET_ADMIN_PASSWORD",
                    "ADMIN",
                    String.valueOf(adminId),
                    Map.of(),
                    httpRequest.getRemoteAddr()
            );
            return ApiResult.ok("管理员密码已重置");
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }
}
