package com.evcharging.app.domain.entity;

import lombok.Data;
import jakarta.persistence.*;
import java.time.LocalDateTime;

@Data
@Entity
@Table(name = "t_favorite", indexes = {
    @Index(name = "idx_fav_user", columnList = "user_id"),
    @Index(name = "idx_fav_station", columnList = "station_id")
}, uniqueConstraints = {
    @UniqueConstraint(columnNames = {"user_id", "station_id"})
})
public class Favorite {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "station_id", length = 50, nullable = false)
    private String stationId;

    @Column(name = "create_time")
    private LocalDateTime createTime;

    @PrePersist
    protected void onCreate() {
        if (createTime == null) createTime = LocalDateTime.now();
    }
}
