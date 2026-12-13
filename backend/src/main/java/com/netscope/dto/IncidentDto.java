package com.netscope.dto;
import com.netscope.model.Incident;
import java.time.Instant;
import java.util.UUID;
public record IncidentDto(UUID id, UUID targetId, String targetName, Incident.IncidentStatus status, String failureReason, Instant startedAt, Instant resolvedAt, Long durationSeconds) {
 public static IncidentDto from(Incident i){return new IncidentDto(i.getId(),i.getTarget().getId(),i.getTarget().getName(),i.getStatus(),i.getFailureReason(),i.getStartedAt(),i.getResolvedAt(),java.time.Duration.between(i.getStartedAt(),i.getResolvedAt()==null?Instant.now():i.getResolvedAt()).getSeconds());}
}
