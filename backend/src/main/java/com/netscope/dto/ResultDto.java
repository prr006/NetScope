package com.netscope.dto;
import com.netscope.model.*;
import java.time.Instant;
import java.util.UUID;
public record ResultDto(UUID id, UUID targetId, TargetStatus status, long responseTimeMs, Integer httpStatus, String errorMessage, Instant checkedAt) {
 public static ResultDto from(MonitoringResult r){return new ResultDto(r.getId(),r.getTarget().getId(),r.getStatus(),r.getResponseTimeMs(),r.getHttpStatus(),r.getErrorMessage(),r.getCheckedAt());}
}
