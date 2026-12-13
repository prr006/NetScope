package com.netscope.dto;

import com.netscope.model.TargetType;
import jakarta.validation.constraints.*;

public record TargetRequest(
 @NotBlank @Size(max=120) String name,
 @NotNull TargetType type,
 @Size(max=2048) String url,
 @Size(max=253) String hostname,
 @Min(1) @Max(65535) Integer port,
 @Pattern(regexp="GET|HEAD") String httpMethod,
 @Min(100) @Max(599) Integer expectedStatusMin,
 @Min(100) @Max(599) Integer expectedStatusMax,
 @Min(100) @Max(30000) Integer connectionTimeoutMs,
 @Min(100) @Max(60000) Integer requestTimeoutMs,
 @Min(10) @Max(86400) Integer intervalSeconds,
 Boolean enabled
) {}
