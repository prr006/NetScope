package com.netscope.dto;
import java.util.List;
public record AuthUserDto(String username, List<String> roles) {}
