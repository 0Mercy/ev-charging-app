package com.evcharging.app.repository;

import com.evcharging.app.domain.entity.AdminAuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminAuditLogRepository extends JpaRepository<AdminAuditLog, Long> {
    Page<AdminAuditLog> findByAdminUserIdOrderByCreateTimeDesc(Long adminUserId, Pageable pageable);
}
