package com.netscope.dto;
import com.netscope.model.*;
import java.time.Instant;
import java.util.UUID;
public record TargetDto(UUID id, String name, TargetType type, String url, String hostname, Integer port, String httpMethod, int expectedStatusMin, int expectedStatusMax, int connectionTimeoutMs, int requestTimeoutMs, int intervalSeconds, boolean enabled, TargetStatus currentStatus, Instant lastCheckedAt, Long lastResponseMs, Instant createdAt, Instant updatedAt) {
 public static TargetDto from(MonitoredTarget t){return new TargetDto(t.getId(),t.getName(),t.getType(),t.getUrl(),t.getHostname(),t.getPort(),t.getHttpMethod(),t.getExpectedStatusMin(),t.getExpectedStatusMax(),t.getConnectionTimeoutMs(),t.getRequestTimeoutMs(),t.getIntervalSeconds(),t.isEnabled(),t.getCurrentStatus(),t.getLastCheckedAt(),t.getLastResponseMs(),t.getCreatedAt(),t.getUpdatedAt());}
}
