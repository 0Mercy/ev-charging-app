package com.evcharging.app.domain.entity;

import lombok.Data;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "t_charging_pile")
public class ChargingPile {

    @Id
    @Column(name = "pile_id", length = 50)
    private String pileId;

    @Column(name = "station_id", length = 50)
    private String stationId;

    @Column(name = "pile_name")
    private String pileName;

    /**
     * 0-空闲, 1-充电中, 2-故障, 3-离线
     */
    private Integer status;

    /** 额定功率 kW */
    @Column(name = "power_rating", precision = 8, scale = 2)
    private BigDecimal powerRating;

    /** 当前实时功率 kW */
    @Column(name = "current_power", precision = 8, scale = 2)
    private BigDecimal currentPower;

    /** 当前实时电压 V */
    @Column(name = "current_voltage", precision = 8, scale = 1)
    private BigDecimal currentVoltage;

    /** 当前实时电流 A */
    @Column(name = "current_current", precision = 8, scale = 1)
    private BigDecimal currentCurrent;

    /** 累计充电量 kWh (从电表读取) */
    @Column(name = "accumulated_energy", precision = 10, scale = 4)
    private BigDecimal accumulatedEnergy;

    private Double latitude;
    private Double longitude;

    @Column(name = "last_heartbeat")
    private LocalDateTime lastHeartbeat;
}
