package com.evcharging.app.domain.entity;

import lombok.Data;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "t_user")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "open_id", unique = true, nullable = false)
    private String openId;

    @Column(length = 50)
    private String nickname;

    @Column(name = "avatar_url", length = 512)
    private String avatarUrl;

    @Column(length = 20)
    private String phone;

    @Column(precision = 10, scale = 2)
    private BigDecimal balance;

    /**
     * 用户状态: 0=正常, 1=已封禁
     */
    @Column(nullable = false, columnDefinition = "int default 0")
    private Integer status = 0;

    @Column(name = "create_time")
    private LocalDateTime createTime;
}
