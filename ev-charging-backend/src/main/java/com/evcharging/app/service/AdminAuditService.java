package com.evcharging.app.service;

import com.evcharging.app.domain.dto.AdminProfile;
import com.evcharging.app.domain.entity.AdminAuditLog;
import com.evcharging.app.repository.AdminAuditLogRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Map;

@Service
public class AdminAuditService {

    private final AdminAuditLogRepository adminAuditLogRepository;
    private final ObjectMapper objectMapper;

    public AdminAuditService(AdminAuditLogRepository adminAuditLogRepository, ObjectMapper objectMapper) {
        this.adminAuditLogRepository = adminAuditLogRepository;
        this.objectMapper = objectMapper;
    }

    public void log(AdminProfile admin, String action, String targetType, String targetId, Map<String, Object> detail, String requestIp) {
        try {
            AdminAuditLog log = new AdminAuditLog();
            log.setAdminUserId(admin.getId());
            log.setAdminUsername(admin.getUsername());
            log.setAction(action);
            log.setTargetType(targetType);
            log.setTargetId(targetId);
            log.setDetailJson(detail == null ? null : objectMapper.writeValueAsString(detail));
            log.setRequestIp(requestIp);
            log.setCreateTime(LocalDateTime.now());
            adminAuditLogRepository.save(log);
        } catch (Exception ignored) {
        }
    }
}
