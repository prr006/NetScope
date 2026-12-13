package com.netscope;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.HttpCookie;
import java.net.URI;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.simp.stomp.StompFrameHandler;
import org.springframework.messaging.simp.stomp.StompHeaders;
import org.springframework.messaging.simp.stomp.StompSession;
import org.springframework.messaging.simp.stomp.StompSessionHandlerAdapter;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.web.socket.WebSocketHttpHeaders;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.messaging.WebSocketStompClient;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@EnabledIfEnvironmentVariable(named="NETSCOPE_POSTGRES_TESTS",matches="true")
class WebSocketSecurityIntegrationTest {
 @LocalServerPort int port;
 @Autowired ObjectMapper mapper;
 private CookieManager cookies;
 private HttpClient authenticated;
 private String csrfToken;
 private String csrfHeader;
 private String targetId;
 private WebSocketStompClient stomp;
 private ServerSocket probe;
 private Thread probeWorker;

 @DynamicPropertySource static void properties(DynamicPropertyRegistry registry){PostgresTestSupport.properties(registry);}
 @BeforeEach void login() throws Exception {
  cookies=new CookieManager(null,CookiePolicy.ACCEPT_ALL);
  authenticated=HttpClient.newBuilder().cookieHandler(cookies).build();
  HttpResponse<String> csrf=authenticated.send(HttpRequest.newBuilder(uri("/api/auth/csrf")).GET().build(),HttpResponse.BodyHandlers.ofString());
  assertEquals(200,csrf.statusCode());Map<?,?> csrfBody=mapper.readValue(csrf.body(),Map.class);csrfToken=(String)csrfBody.get("token");csrfHeader=(String)csrfBody.get("headerName");
  String login=mapper.writeValueAsString(Map.of("username",PostgresTestSupport.ADMIN_USERNAME,"password",PostgresTestSupport.ADMIN_PASSWORD));
  HttpResponse<String> response=send("POST","/api/auth/login",login);
  assertEquals(200,response.statusCode(),response.body());assertEquals(200,send("GET","/api/auth/me",null).statusCode());
 }
 @AfterEach void cleanup() throws Exception {if(stomp!=null)stomp.stop();if(targetId!=null&&authenticated!=null)send("DELETE","/api/targets/"+targetId,null);if(probe!=null)probe.close();if(probeWorker!=null)probeWorker.join(1000);}

 @Test void loginProtectsApisAndAuthenticatedSubscribersReceiveManualCheckEventsAcrossReconnects() throws Exception {
  HttpClient anonymous=HttpClient.newHttpClient();
  assertEquals(401,anonymous.send(HttpRequest.newBuilder(uri("/api/dashboard/summary")).GET().build(),HttpResponse.BodyHandlers.discarding()).statusCode());
  assertEquals(200,anonymous.send(HttpRequest.newBuilder(uri("/actuator/health")).GET().build(),HttpResponse.BodyHandlers.discarding()).statusCode());
  assertUnauthorizedWebSocket();

  probe=new ServerSocket(0,2,InetAddress.getLoopbackAddress());
  probeWorker=new Thread(()->{for(int i=0;i<2;i++){try(Socket accepted=probe.accept()){}catch(Exception ignored){return;}}},"netscope-test-tcp-probe");probeWorker.setDaemon(true);probeWorker.start();
  String create=mapper.writeValueAsString(Map.of("name","authenticated-ws-target-"+System.nanoTime(),"type","TCP","hostname","127.0.0.1","port",probe.getLocalPort(),"connectionTimeoutMs",1000,"requestTimeoutMs",1000,"intervalSeconds",3600,"enabled",false));
  HttpResponse<String> created=send("POST","/api/targets",create);assertEquals(200,created.statusCode(),created.body());targetId=String.valueOf(mapper.readTree(created.body()).get("id").asText());

  StompSession first=connectAuthenticated();CompletableFuture<Map<String,Object>> firstEvent=subscribeForResult(first);Thread.sleep(150);
  assertEquals(200,send("POST","/api/targets/"+targetId+"/check","{}").statusCode());
  assertEquals(targetId,firstEvent.get(5,TimeUnit.SECONDS).get("targetId"));first.disconnect();

  StompSession reconnected=connectAuthenticated();CompletableFuture<Map<String,Object>> secondEvent=subscribeForResult(reconnected);Thread.sleep(150);
  assertEquals(200,send("POST","/api/targets/"+targetId+"/check","{}").statusCode());
  assertEquals(targetId,secondEvent.get(5,TimeUnit.SECONDS).get("targetId"));reconnected.disconnect();
 }

 private void assertUnauthorizedWebSocket() throws Exception {
  WebSocketStompClient unauthenticated=newClient();WebSocketHttpHeaders headers=new WebSocketHttpHeaders();headers.setOrigin("http://localhost");StompHeaders connect=new StompHeaders();
  CompletableFuture<StompSession> future=unauthenticated.connectAsync(wsUrl(),headers,connect,new StompSessionHandlerAdapter(){});
  assertThrows(Exception.class,()->future.get(5,TimeUnit.SECONDS));unauthenticated.stop();
 }
 private StompSession connectAuthenticated() throws Exception {
  stomp=newClient();WebSocketHttpHeaders handshake=new WebSocketHttpHeaders();handshake.setOrigin("http://localhost");handshake.add(HttpHeaders.COOKIE,cookieHeader());StompHeaders connect=new StompHeaders();connect.add(csrfHeader,csrfToken);
  return stomp.connectAsync(wsUrl(),handshake,connect,new StompSessionHandlerAdapter(){}).get(8,TimeUnit.SECONDS);
 }
 private CompletableFuture<Map<String,Object>> subscribeForResult(StompSession session){CompletableFuture<Map<String,Object>> result=new CompletableFuture<>();session.subscribe("/topic/results",new StompFrameHandler(){public java.lang.reflect.Type getPayloadType(StompHeaders headers){return Map.class;}@SuppressWarnings("unchecked")public void handleFrame(StompHeaders headers,Object payload){Map<String,Object> event=(Map<String,Object>)payload;if(targetId.equals(String.valueOf(event.get("targetId"))))result.complete(event);}});return result;}
 private WebSocketStompClient newClient(){WebSocketStompClient client=new WebSocketStompClient(new StandardWebSocketClient());client.setMessageConverter(new MappingJackson2MessageConverter());return client;}
 private String cookieHeader(){return cookies.getCookieStore().getCookies().stream().map(cookie->cookie.getName()+"="+cookie.getValue()).reduce((a,b)->a+"; "+b).orElseThrow();}
 private String wsUrl(){return "ws://localhost:"+port+"/ws";}
 private URI uri(String path){return URI.create("http://localhost:"+port+path);}
 private HttpResponse<String> send(String method,String path,String body)throws Exception{HttpRequest.Builder request=HttpRequest.newBuilder(uri(path)).header("Accept","application/json");if(body!=null)request.header("Content-Type","application/json");if(!method.equals("GET"))request.header(csrfHeader,csrfToken);request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body));return authenticated.send(request.build(),HttpResponse.BodyHandlers.ofString());}
}
