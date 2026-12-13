package com.netscope;
import java.util.UUID;
import org.springframework.test.context.DynamicPropertyRegistry;
public final class PostgresTestSupport {
 private PostgresTestSupport(){}
 public static final String ADMIN_USERNAME=System.getenv().getOrDefault("NETSCOPE_TEST_ADMIN_USERNAME","netscope-it-admin");
 public static final String ADMIN_PASSWORD=System.getenv().getOrDefault("NETSCOPE_TEST_ADMIN_PASSWORD","it-only-"+UUID.randomUUID()+"-Q7!");
 public static void properties(DynamicPropertyRegistry registry){
  registry.add("netscope.auth.bootstrap.username",()->ADMIN_USERNAME);
  registry.add("netscope.auth.bootstrap.password",()->ADMIN_PASSWORD);
  registry.add("netscope.security.allow-private-addresses",()->true);
  registry.add("netscope.websocket.allowed-origins",()->"http://localhost,http://localhost:5173");
 }
}
