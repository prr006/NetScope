package com.netscope.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="monitored_target") @Getter @Setter @NoArgsConstructor
public class MonitoredTarget {
    @Id private UUID id;
    @Column(nullable=false, length=120) private String name;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=10) private TargetType type;
    @Column(length=2048) private String url;
    @Column(length=253) private String hostname;
    private Integer port;
    @Column(name="http_method", nullable=false, length=8) private String httpMethod="GET";
    @Column(name="expected_status_min", nullable=false) private int expectedStatusMin=200;
    @Column(name="expected_status_max", nullable=false) private int expectedStatusMax=399;
    @Column(name="connection_timeout_ms", nullable=false) private int connectionTimeoutMs;
    @Column(name="request_timeout_ms", nullable=false) private int requestTimeoutMs;
    @Column(name="interval_seconds", nullable=false) private int intervalSeconds;
    @Column(nullable=false) private boolean enabled=true;
    @Enumerated(EnumType.STRING) @Column(name="current_status", nullable=false, length=10) private TargetStatus currentStatus=TargetStatus.UNKNOWN;
    @Column(name="last_checked_at") private Instant lastCheckedAt;
    @Column(name="last_response_ms") private Long lastResponseMs;
    @Column(name="created_at", nullable=false) private Instant createdAt;
    @Column(name="updated_at", nullable=false) private Instant updatedAt;
    @PrePersist void created(){ if(id==null)id=UUID.randomUUID(); createdAt=Instant.now(); updatedAt=createdAt; }
    @PreUpdate void updated(){ updatedAt=Instant.now(); }
}
