package com.evcharging.app.domain.entity;

import lombok.Data;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "t_charging_order", indexes = {
    @Index(name = "idx_order_user", columnList = "user_id"),
    @Index(name = "idx_order_pile", columnList = "pile_id"),
    @Index(name = "idx_order_status", columnList = "status"),
    @Index(name = "idx_order_start_time", columnList = "start_time")
})
public class ChargingOrder {

    @Id
    @Column(name = "order_id", length = 50)
    private String orderId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "pile_id", length = 50, nullable = false)
    private String pileId;

    @Column(name = "station_id", length = 50)
    private String stationId;

    @Column(name = "start_time", nullable = false)
    private LocalDateTime startTime;

    @Column(name = "end_time")
    private LocalDateTime endTime;

    /** 充电开始时电表读数 kWh */
    @Column(name = "start_electricity", precision = 10, scale = 4)
    private BigDecimal startElectricity;

    /** 充电结束时电表读数 kWh */
    @Column(name = "end_electricity", precision = 10, scale = 4)
    private BigDecimal endElectricity;

    /** 总充电量 kWh = endElectricity - startElectricity */
    @Column(name = "total_electricity", precision = 8, scale = 2)
    private BigDecimal totalElectricity;

    /** 电费(峰平谷合计) */
    @Column(name = "electricity_fee", precision = 8, scale = 2)
    private BigDecimal electricityFee;

    /** 服务费 */
    @Column(name = "service_fee", precision = 8, scale = 2)
    private BigDecimal serviceFee;

    /** 总费用 = 电费 + 服务费 */
    @Column(name = "total_fee", precision = 8, scale = 2)
    private BigDecimal totalFee;

    /** 碳减排量 kg (按每度电减排0.5kg估算) */
    @Column(name = "carbon_emission", precision = 8, scale = 2)
    private BigDecimal carbonEmission;

    /** 分时计费明细 JSON (峰/平/谷各时段的电量、电价、费用) */
    @Column(name = "billing_detail", columnDefinition = "TEXT")
    private String billingDetail;

    /**
     * 0-进行中, 1-待支付, 2-已完成, 3-已取消
     */
    @Column(nullable = false)
    private Integer status;

    @Column(name = "pay_time")
    private LocalDateTime payTime;

    @Column(name = "create_time")
    private LocalDateTime createTime;

    @PrePersist
    protected void onCreate() {
        if (createTime == null) {
            createTime = LocalDateTime.now();
        }
        if (status == null) {
            status = 0;
        }
    }
}
