package com.evcharging.app.controller;

import com.evcharging.app.config.AdminAuthContext;
import com.evcharging.app.config.AdminRoleGuard;
import com.evcharging.app.domain.dto.*;
import com.evcharging.app.domain.entity.AdminAuditLog;
import com.evcharging.app.domain.entity.AdminUser;
import com.evcharging.app.domain.entity.User;
import com.evcharging.app.repository.AdminAuditLogRepository;
import com.evcharging.app.repository.UserRepository;
import com.evcharging.app.service.AdminAuditService;
import com.evcharging.app.service.AdminUserService;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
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
    private final AdminAuditLogRepository adminAuditLogRepository;
    private final AdminUserService adminUserService;
    private final AdminAuditService adminAuditService;
    private final ObjectMapper objectMapper;

    public UserManagementController(UserRepository userRepository,
                                    AdminAuditLogRepository adminAuditLogRepository,
                                    AdminUserService adminUserService,
                                    AdminAuditService adminAuditService,
                                    ObjectMapper objectMapper) {
        this.userRepository = userRepository;
        this.adminAuditLogRepository = adminAuditLogRepository;
        this.adminUserService = adminUserService;
        this.adminAuditService = adminAuditService;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/list")
    public ApiResult<Map<String, Object>> getUserList(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Integer status,
            HttpServletRequest httpRequest) {
        try {
            AdminRoleGuard.require(AdminAuthContext.currentAdmin(httpRequest), "SUPER_ADMIN", "OPS", "FINANCE", "CSR");
            Page<User> userPage = status != null
                    ? userRepository.findByStatus(status, org.springframework.data.domain.PageRequest.of(page, size, org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "createTime")))
                    : userRepository.findAll(org.springframework.data.domain.PageRequest.of(page, size, org.springframework.data.domain.Sort.by(org.springframework.data.domain.Sort.Direction.DESC, "createTime")));

            Map<String, Object> result = new HashMap<>();
            result.put("users", userPage.getContent());
            result.put("total", userPage.getTotalElements());
            result.put("page", page);
            result.put("size", size);
            return ApiResult.ok(result);
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }

    @GetMapping("/{userId}")
    public ApiResult<User> getUserDetail(@PathVariable Long userId,
                                         HttpServletRequest httpRequest) {
        try {
            AdminRoleGuard.require(AdminAuthContext.currentAdmin(httpRequest), "SUPER_ADMIN", "OPS", "FINANCE", "CSR");
            return userRepository.findById(userId)
                    .map(ApiResult::ok)
                    .orElse(ApiResult.fail("用户不存在"));
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }

    @PostMapping("/{userId}/ban")
    public ApiResult<String> banUser(@PathVariable Long userId,
                                     @RequestBody Map<String, Boolean> request,
                                     HttpServletRequest httpRequest) {
        try {
            AdminRoleGuard.require(AdminAuthContext.currentAdmin(httpRequest), "SUPER_ADMIN", "OPS", "CSR");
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
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }

    @PostMapping("/{userId}/adjust-balance")
    public ApiResult<String> adjustBalance(@PathVariable Long userId,
                                           @RequestBody Map<String, Object> request,
                                           HttpServletRequest httpRequest) {
        try {
            AdminRoleGuard.require(AdminAuthContext.currentAdmin(httpRequest), "SUPER_ADMIN", "FINANCE");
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
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }

    @GetMapping("/{userId}/recharge-history")
    public ApiResult<List<Map<String, Object>>> getRechargeHistory(@PathVariable Long userId,
                                                                   HttpServletRequest httpRequest) {
        try {
            AdminRoleGuard.require(AdminAuthContext.currentAdmin(httpRequest), "SUPER_ADMIN", "FINANCE", "CSR");
            if (!userRepository.existsById(userId)) {
                return ApiResult.fail("用户不存在");
            }

            List<AdminAuditLog> logs = adminAuditLogRepository
                    .findByTargetTypeAndTargetIdAndActionOrderByCreateTimeDesc("USER", String.valueOf(userId), "ADJUST_USER_BALANCE");

            List<Map<String, Object>> items = logs.stream().map(log -> {
                Map<String, Object> detail = new HashMap<>();
                try {
                    if (log.getDetailJson() != null && !log.getDetailJson().isBlank()) {
                        detail = objectMapper.readValue(log.getDetailJson(), new TypeReference<Map<String, Object>>() {});
                    }
                } catch (Exception ignored) {
                }
                Map<String, Object> item = new HashMap<>();
                item.put("id", log.getId());
                item.put("adminUsername", log.getAdminUsername());
                item.put("createTime", log.getCreateTime());
                item.put("amount", detail.getOrDefault("amount", ""));
                item.put("reason", detail.getOrDefault("reason", ""));
                item.put("balance", detail.getOrDefault("balance", ""));
                return item;
            }).toList();

            return ApiResult.ok(items);
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }

    @GetMapping("/admin-accounts")
    public ApiResult<Map<String, Object>> listAdminAccounts(@RequestParam(defaultValue = "0") int page,
                                                            @RequestParam(defaultValue = "20") int size,
                                                            HttpServletRequest httpRequest) {
        try {
            AdminRoleGuard.require(AdminAuthContext.currentAdmin(httpRequest), "SUPER_ADMIN");
            Page<AdminUser> result = adminUserService.listAdmins(page, size);
            return ApiResult.ok(Map.of(
                    "admins", result.getContent(),
                    "total", result.getTotalElements(),
                    "page", page,
                    "size", size
            ));
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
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
