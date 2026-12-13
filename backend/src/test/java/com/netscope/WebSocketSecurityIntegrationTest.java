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
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.mock.web.MockHttpServletRequest;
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
 @Autowired @Qualifier("apiCorsConfigurationSource") CorsConfigurationSource corsSource;
 private CookieManager cookies;
 private HttpClient authenticated;
 private String csrfToken;
 private String stompCsrfToken;
 private String csrfHeader;
 private String targetId;
 private WebSocketStompClient stomp;
 private ServerSocket probe;
 private Thread probeWorker;

 @DynamicPropertySource static void properties(DynamicPropertyRegistry registry){PostgresTestSupport.properties(registry);}
 @BeforeEach void login() throws Exception {
  cookies=new CookieManager(null,CookiePolicy.ACCEPT_ALL);
  authenticated=HttpClient.newBuilder().cookieHandler(cookies).build();
  HttpResponse<String> csrf=authenticated.send(HttpRequest.newBuilder(uri("/api/auth/csrf")).header("Origin","http://localhost:5173").GET().build(),HttpResponse.BodyHandlers.ofString());
  assertEquals(200,csrf.statusCode());Map<?,?> csrfBody=mapper.readValue(csrf.body(),Map.class);csrfHeader=(String)csrfBody.get("headerName");stompCsrfToken=(String)csrfBody.get("token");
  // Match the React SPA: it copies the readable XSRF-TOKEN cookie into X-XSRF-TOKEN.
  csrfToken=cookies.getCookieStore().getCookies().stream().filter(cookie->"XSRF-TOKEN".equals(cookie.getName())).map(HttpCookie::getValue).findFirst().orElseThrow();
  String login=mapper.writeValueAsString(Map.of("username",PostgresTestSupport.ADMIN_USERNAME,"password",PostgresTestSupport.ADMIN_PASSWORD));
  HttpResponse<String> response=send("POST","/api/auth/login",login);
  assertEquals(200,response.statusCode(),response.body());
  assertTrue(cookies.getCookieStore().getCookies().stream().anyMatch(cookie->"JSESSIONID".equals(cookie.getName())),"login must persist a session cookie");
  HttpResponse<String> me=send("GET","/api/auth/me",null);assertEquals(200,me.statusCode());assertEquals(PostgresTestSupport.ADMIN_USERNAME,mapper.readTree(me.body()).get("username").asText());
 }
 @AfterEach void cleanup() throws Exception {if(stomp!=null)stomp.stop();if(targetId!=null&&authenticated!=null)send("DELETE","/api/targets/"+targetId,null);if(probe!=null)probe.close();if(probeWorker!=null)probeWorker.join(1000);}

 @Test void crossOriginBrowserFlowAllowsCsrfPreflightAndPersistsSession() throws Exception {
  String origin="http://localhost:5173";MockHttpServletRequest corsRequest=new MockHttpServletRequest("OPTIONS","/api/auth/login");corsRequest.addHeader("Origin",origin);corsRequest.addHeader("Access-Control-Request-Method","POST");CorsConfiguration corsConfig=corsSource.getCorsConfiguration(corsRequest);assertNotNull(corsConfig,"no API CORS configuration matched /api/auth/login");assertTrue(corsConfig.getAllowedOrigins().contains(origin),"allowed origins="+corsConfig.getAllowedOrigins());assertTrue(corsConfig.getAllowedMethods().contains("POST"),"allowed methods="+corsConfig.getAllowedMethods());
  CookieManager browserCookies=new CookieManager(null,CookiePolicy.ACCEPT_ALL);HttpClient browser=HttpClient.newBuilder().cookieHandler(browserCookies).build();
  HttpResponse<String> csrf=browser.send(HttpRequest.newBuilder(uri("/api/auth/csrf")).header("Origin",origin).GET().build(),HttpResponse.BodyHandlers.ofString());assertEquals(200,csrf.statusCode());
  Map<?,?> body=mapper.readValue(csrf.body(),Map.class);String token=(String)body.get("token");String header=(String)body.get("headerName");
  HttpClient corsClient=HttpClient.newHttpClient();HttpResponse<String> preflight=null;
  for(String requestedHeaders:List.of("","content-type","x-xsrf-token","content-type,"+header.toLowerCase())){
   HttpRequest.Builder options=HttpRequest.newBuilder(uri("/api/auth/login")).header("Origin",origin).header("Access-Control-Request-Method","POST");
   if(!requestedHeaders.isEmpty())options.header("Access-Control-Request-Headers",requestedHeaders);
   preflight=corsClient.send(options.method("OPTIONS",HttpRequest.BodyPublishers.noBody()).build(),HttpResponse.BodyHandlers.ofString());
   assertEquals(200,preflight.statusCode(),"CORS preflight denied for headers='"+requestedHeaders+"': body="+preflight.body()+" responseHeaders="+preflight.headers().map());
  }
  assertEquals(origin,preflight.headers().firstValue("Access-Control-Allow-Origin").orElse(null));assertEquals("true",preflight.headers().firstValue("Access-Control-Allow-Credentials").orElse(null));
  String payload=mapper.writeValueAsString(Map.of("username",PostgresTestSupport.ADMIN_USERNAME,"password",PostgresTestSupport.ADMIN_PASSWORD));
  HttpResponse<String> login=browser.send(HttpRequest.newBuilder(uri("/api/auth/login")).header("Origin",origin).header("Content-Type","application/json").header(header,token).POST(HttpRequest.BodyPublishers.ofString(payload)).build(),HttpResponse.BodyHandlers.ofString());
  assertEquals(200,login.statusCode(),login.body());assertTrue(browserCookies.getCookieStore().getCookies().stream().anyMatch(cookie->"JSESSIONID".equals(cookie.getName())));
  HttpResponse<String> me=browser.send(HttpRequest.newBuilder(uri("/api/auth/me")).header("Origin",origin).GET().build(),HttpResponse.BodyHandlers.ofString());assertEquals(200,me.statusCode());assertEquals(PostgresTestSupport.ADMIN_USERNAME,mapper.readTree(me.body()).get("username").asText());
 }

 @Test void invalidCredentialsReturnJsonAndMissingCsrfIsRejected() throws Exception {
  CookieManager badCookies=new CookieManager(null,CookiePolicy.ACCEPT_ALL);HttpClient badClient=HttpClient.newBuilder().cookieHandler(badCookies).build();
  HttpResponse<String> csrf=badClient.send(HttpRequest.newBuilder(uri("/api/auth/csrf")).GET().build(),HttpResponse.BodyHandlers.ofString());assertEquals(200,csrf.statusCode());Map<?,?> csrfBody=mapper.readValue(csrf.body(),Map.class);String header=(String)csrfBody.get("headerName");String rawToken=badCookies.getCookieStore().getCookies().stream().filter(cookie->"XSRF-TOKEN".equals(cookie.getName())).map(HttpCookie::getValue).findFirst().orElseThrow();
  String invalid=mapper.writeValueAsString(Map.of("username",PostgresTestSupport.ADMIN_USERNAME,"password","incorrect-password"));
  HttpResponse<String> rejected=badClient.send(HttpRequest.newBuilder(uri("/api/auth/login")).header("Content-Type","application/json").header(header,rawToken).POST(HttpRequest.BodyPublishers.ofString(invalid)).build(),HttpResponse.BodyHandlers.ofString());
  assertEquals(401,rejected.statusCode());assertEquals("Invalid username or password",mapper.readTree(rejected.body()).get("error").asText());
  CookieManager noCsrfCookies=new CookieManager(null,CookiePolicy.ACCEPT_ALL);HttpClient noCsrf=HttpClient.newBuilder().cookieHandler(noCsrfCookies).build();noCsrf.send(HttpRequest.newBuilder(uri("/api/auth/csrf")).GET().build(),HttpResponse.BodyHandlers.discarding());
  String valid=mapper.writeValueAsString(Map.of("username",PostgresTestSupport.ADMIN_USERNAME,"password",PostgresTestSupport.ADMIN_PASSWORD));
  HttpResponse<String> csrfRejected=noCsrf.send(HttpRequest.newBuilder(uri("/api/auth/login")).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(valid)).build(),HttpResponse.BodyHandlers.ofString());assertEquals(401,csrfRejected.statusCode());
 }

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
  stomp=newClient();WebSocketHttpHeaders handshake=new WebSocketHttpHeaders();handshake.setOrigin("http://localhost");handshake.add(HttpHeaders.COOKIE,cookieHeader());StompHeaders connect=new StompHeaders();connect.add(csrfHeader,stompCsrfToken);
  return stomp.connectAsync(wsUrl(),handshake,connect,new StompSessionHandlerAdapter(){}).get(8,TimeUnit.SECONDS);
 }
 private CompletableFuture<Map<String,Object>> subscribeForResult(StompSession session){CompletableFuture<Map<String,Object>> result=new CompletableFuture<>();session.subscribe("/topic/results",new StompFrameHandler(){public java.lang.reflect.Type getPayloadType(StompHeaders headers){return Map.class;}@SuppressWarnings("unchecked")public void handleFrame(StompHeaders headers,Object payload){Map<String,Object> event=(Map<String,Object>)payload;if(targetId.equals(String.valueOf(event.get("targetId"))))result.complete(event);}});return result;}
 private WebSocketStompClient newClient(){WebSocketStompClient client=new WebSocketStompClient(new StandardWebSocketClient());client.setMessageConverter(new MappingJackson2MessageConverter());return client;}
 private String cookieHeader(){return cookies.getCookieStore().getCookies().stream().map(cookie->cookie.getName()+"="+cookie.getValue()).reduce((a,b)->a+"; "+b).orElseThrow();}
 private String wsUrl(){return "ws://localhost:"+port+"/ws";}
 private URI uri(String path){return URI.create("http://localhost:"+port+path);}
 private HttpResponse<String> send(String method,String path,String body)throws Exception{HttpRequest.Builder request=HttpRequest.newBuilder(uri(path)).header("Accept","application/json").header("Origin","http://localhost:5173");if(body!=null)request.header("Content-Type","application/json");if(!method.equals("GET"))request.header(csrfHeader,csrfToken);request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body));return authenticated.send(request.build(),HttpResponse.BodyHandlers.ofString());}
}
