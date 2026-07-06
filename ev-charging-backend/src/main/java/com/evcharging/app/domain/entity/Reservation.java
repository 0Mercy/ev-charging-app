package com.evcharging.app.domain.entity;

import lombok.Data;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "t_reservation", indexes = {
    @Index(name = "idx_resv_user", columnList = "user_id"),
    @Index(name = "idx_resv_pile", columnList = "pile_id"),
    @Index(name = "idx_resv_time", columnList = "reserve_start")
})
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "pile_id", length = 50, nullable = false)
    private String pileId;

    @Column(name = "station_id", length = 50)
    private String stationId;

    /** 预约开始时间 */
    @Column(name = "reserve_start", nullable = false)
    private LocalDateTime reserveStart;

    /** 预约结束时间 */
    @Column(name = "reserve_end", nullable = false)
    private LocalDateTime reserveEnd;

    /**
     * 预约状态:
     * 0-已预约 (待使用)
     * 1-已使用 (转为充电订单)
     * 2-已取消
     * 3-已过期 (未在预约时间内使用)
     */
    @Column(nullable = false)
    private Integer status;

    @Column(name = "create_time")
    private LocalDateTime createTime;

    @Column(name = "cancel_time")
    private LocalDateTime cancelTime;

    @Column(length = 200)
    private String remark;

    @PrePersist
    protected void onCreate() {
        if (createTime == null) createTime = LocalDateTime.now();
        if (status == null) status = 0;
    }
}
