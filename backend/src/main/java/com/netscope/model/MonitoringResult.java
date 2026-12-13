package com.netscope.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="monitoring_result", indexes=@Index(name="idx_result_target_time", columnList="target_id, checked_at")) @Getter @Setter @NoArgsConstructor
public class MonitoringResult {
    @Id private UUID id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="target_id", nullable=false) private MonitoredTarget target;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=10) private TargetStatus status;
    @Column(name="response_time_ms", nullable=false) private long responseTimeMs;
    @Column(name="http_status") private Integer httpStatus;
    @Column(name="error_message", length=500) private String errorMessage;
    @Column(name="checked_at", nullable=false) private Instant checkedAt;
    @PrePersist void init(){if(id==null)id=UUID.randomUUID(); if(checkedAt==null)checkedAt=Instant.now();}
}
