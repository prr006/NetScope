package com.netscope.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="incident") @Getter @Setter @NoArgsConstructor
public class Incident {
    @Id private UUID id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="target_id", nullable=false) private MonitoredTarget target;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=10) private IncidentStatus status;
    @Column(name="failure_reason", nullable=false, length=500) private String failureReason;
    @Column(name="started_at", nullable=false) private Instant startedAt;
    @Column(name="resolved_at") private Instant resolvedAt;
    @PrePersist void init(){if(id==null)id=UUID.randomUUID(); if(startedAt==null)startedAt=Instant.now();}
    public enum IncidentStatus { ACTIVE, RESOLVED }
}
