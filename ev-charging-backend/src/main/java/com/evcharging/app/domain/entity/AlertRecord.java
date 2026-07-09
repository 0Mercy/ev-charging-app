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

    @Column(name = "resolved_by", length = 64)
    private String resolvedBy;

    @Column(name = "resolve_note", length = 500)
    private String resolveNote;

    @Column(name = "follow_up_count")
    private Integer followUpCount;

    @Column(name = "occurrence_count")
    private Integer occurrenceCount;

    @Column(name = "last_follow_up_by", length = 64)
    private String lastFollowUpBy;

    @Column(name = "last_follow_up_note", length = 500)
    private String lastFollowUpNote;

    @Column(name = "assigned_to", length = 64)
    private String assignedTo;

    @Column(name = "assign_note", length = 500)
    private String assignNote;

    @Column(name = "create_time")
    private LocalDateTime createTime;

    @Column(name = "last_occurrence_time")
    private LocalDateTime lastOccurrenceTime;

    @Column(name = "last_follow_up_time")
    private LocalDateTime lastFollowUpTime;

    @Column(name = "assigned_time")
    private LocalDateTime assignedTime;

    @Column(name = "resolve_time")
    private LocalDateTime resolveTime;
}
