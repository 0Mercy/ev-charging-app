package com.evcharging.app.controller;

import com.evcharging.app.config.AdminAuthContext;
import com.evcharging.app.config.AdminRoleGuard;
import com.evcharging.app.domain.dto.ApiResult;
import com.evcharging.app.domain.entity.AdminAuditLog;
import com.evcharging.app.repository.AdminAuditLogRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/audit")
public class AdminAuditController {

    private final AdminAuditLogRepository adminAuditLogRepository;

    public AdminAuditController(AdminAuditLogRepository adminAuditLogRepository) {
        this.adminAuditLogRepository = adminAuditLogRepository;
    }

    @GetMapping("/list")
    public ApiResult<Map<String, Object>> list(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            HttpServletRequest request) {
        try {
            AdminRoleGuard.require(AdminAuthContext.currentAdmin(request), "SUPER_ADMIN");
            Page<AdminAuditLog> result = adminAuditLogRepository.findAll(
                    PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createTime"))
            );
            return ApiResult.ok(Map.of(
                    "logs", result.getContent(),
                    "total", result.getTotalElements(),
                    "page", page,
                    "size", size
            ));
        } catch (Exception e) {
            return ApiResult.fail(e.getMessage());
        }
    }
}
