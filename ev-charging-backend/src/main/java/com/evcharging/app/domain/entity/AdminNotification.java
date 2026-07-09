package com.evcharging.app.domain.entity;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "t_admin_notification")
public class AdminNotification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "admin_user_id", nullable = false)
    private Long adminUserId;

    @Column(name = "admin_username", nullable = false, length = 50)
    private String adminUsername;

    @Column(name = "admin_display_name", length = 100)
    private String adminDisplayName;

    @Column(name = "role_code", length = 30)
    private String roleCode;

    @Column(name = "category", nullable = false, length = 50)
    private String category;

    @Column(name = "title", nullable = false, length = 150)
    private String title;

    @Column(name = "content", nullable = false, length = 4000)
    private String content;

    @Column(name = "related_type", length = 50)
    private String relatedType;

    @Column(name = "related_id", length = 100)
    private String relatedId;

    @Column(name = "priority_level", length = 20)
    private String priorityLevel;

    @Column(name = "sender", length = 50)
    private String sender;

    @Column(name = "read_status", nullable = false)
    private Boolean readStatus = false;

    @Column(name = "read_time")
    private LocalDateTime readTime;

    @Column(name = "create_time", nullable = false)
    private LocalDateTime createTime;
}
