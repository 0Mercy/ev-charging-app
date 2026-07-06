package com.evcharging.app.domain.entity;

import lombok.Data;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "t_alert_record")
public class AlertRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "pile_id", length = 50, nullable = false)
    private String pileId;

    /** OFFLINE / OVER_VOLTAGE / UNDER_VOLTAGE / CHARGE_INTERRUPTED */
    @Column(name = "alert_type", length = 30, nullable = false)
    private String alertType;

    private String message;

    private Boolean resolved;

    @Column(name = "create_time")
    private LocalDateTime createTime;

    @Column(name = "resolve_time")
    private LocalDateTime resolveTime;
}
