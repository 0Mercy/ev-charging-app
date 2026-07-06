package com.evcharging.app.domain.entity;

import lombok.Data;
import jakarta.persistence.*;
import java.math.BigDecimal;

@Data
@Entity
@Table(name = "t_pricing_rule")
public class PricingRule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "station_id", length = 50)
    private String stationId;

    /** 峰 / 平 / 谷 */
    @Column(name = "period_name", length = 10, nullable = false)
    private String periodName;

    /** 时段开始小时 0-23 */
    @Column(name = "start_hour", nullable = false)
    private Integer startHour;

    /** 时段结束小时 0-23 */
    @Column(name = "end_hour", nullable = false)
    private Integer endHour;

    /** 电价 元/度 */
    @Column(name = "price_per_kwh", precision = 8, scale = 4, nullable = false)
    private BigDecimal pricePerKwh;
}
