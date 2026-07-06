package com.evcharging.app.domain.entity;

import lombok.Data;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "t_charging_station")
public class ChargingStation {

    @Id
    @Column(name = "station_id", length = 50)
    private String stationId;

    @Column(nullable = false)
    private String name;

    private String address;

    private Double latitude;
    private Double longitude;

    @Column(name = "total_piles")
    private Integer totalPiles;

    @Column(name = "service_fee", precision = 8, scale = 2)
    private BigDecimal serviceFee;

    /**
     * 0-正常运营, 1-暂停运营
     */
    private Integer status;

    @Column(name = "create_time")
    private LocalDateTime createTime;
}
