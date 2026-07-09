package com.evcharging.app.repository;

import com.evcharging.app.domain.entity.AdminNotification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AdminNotificationRepository extends JpaRepository<AdminNotification, Long> {

    Page<AdminNotification> findByAdminUserIdOrderByCreateTimeDesc(Long adminUserId, Pageable pageable);

    Page<AdminNotification> findByAdminUserIdAndReadStatusOrderByCreateTimeDesc(Long adminUserId, Boolean readStatus, Pageable pageable);

    Page<AdminNotification> findByAdminUserIdAndCategoryOrderByCreateTimeDesc(Long adminUserId, String category, Pageable pageable);

    Page<AdminNotification> findByAdminUserIdAndCategoryAndReadStatusOrderByCreateTimeDesc(Long adminUserId, String category, Boolean readStatus, Pageable pageable);

    long countByAdminUserId(Long adminUserId);

    long countByAdminUserIdAndReadStatus(Long adminUserId, Boolean readStatus);

    long countByAdminUserIdAndPriorityLevelAndReadStatus(Long adminUserId, String priorityLevel, Boolean readStatus);

    List<AdminNotification> findAllByAdminUserIdAndReadStatusOrderByCreateTimeDesc(Long adminUserId, Boolean readStatus);
}
