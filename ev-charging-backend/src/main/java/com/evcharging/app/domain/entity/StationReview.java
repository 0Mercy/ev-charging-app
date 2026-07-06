package com.evcharging.app.domain.entity;

import lombok.Data;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "t_station_review", indexes = {
    @Index(name = "idx_review_station", columnList = "station_id"),
    @Index(name = "idx_review_user", columnList = "user_id")
})
public class StationReview {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "station_id", length = 50, nullable = false)
    private String stationId;

    /** 评分 1-5 星 */
    @Column(nullable = false)
    private Integer rating;

    /** 评价内容 */
    @Column(length = 500)
    private String content;

    /** 充电订单ID (关联实际充电记录, 可选) */
    @Column(name = "order_id", length = 50)
    private String orderId;

    @Column(name = "create_time")
    private LocalDateTime createTime;

    @PrePersist
    protected void onCreate() {
        if (createTime == null) createTime = LocalDateTime.now();
    }
}
