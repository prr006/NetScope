package com.netscope;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class NetScopeApplication {
    public static void main(String[] args) { SpringApplication.run(NetScopeApplication.class, args); }
}
