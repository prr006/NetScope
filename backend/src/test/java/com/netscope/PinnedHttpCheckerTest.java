package com.netscope;

import com.netscope.monitoring.PinnedHttpChecker;import org.junit.jupiter.api.Test;import java.net.*;import java.io.*;import java.nio.charset.StandardCharsets;
import static org.junit.jupiter.api.Assertions.*;
class PinnedHttpCheckerTest {
 @Test void performsLocalHttpGetAndReturnsActualStatus() throws Exception {try(HttpFixture fixture=new HttpFixture(true)){assertEquals(204,new PinnedHttpChecker().check(fixture.uri(),InetAddress.getLoopbackAddress(),"GET",500,1000));fixture.await();}}
 @Test void supportsHeadChecksWithoutFollowingRedirects() throws Exception {try(HttpFixture fixture=new HttpFixture(true)){assertEquals(204,new PinnedHttpChecker().check(fixture.uri(),InetAddress.getLoopbackAddress(),"HEAD",500,1000));fixture.await();}}
 @Test void enforcesRequestTimeoutAgainstAStalledLocalServer() throws Exception {try(HttpFixture fixture=new HttpFixture(false)){assertThrows(SocketTimeoutException.class,()->new PinnedHttpChecker().check(fixture.uri(),InetAddress.getLoopbackAddress(),"GET",500,100));}}
 private static final class HttpFixture implements AutoCloseable {
  private final ServerSocket server;private final Thread worker;
  private HttpFixture(boolean respond) throws IOException{server=new ServerSocket(0,1,InetAddress.getLoopbackAddress());worker=new Thread(()->{try(Socket client=server.accept()){BufferedReader reader=new BufferedReader(new InputStreamReader(client.getInputStream(),StandardCharsets.US_ASCII));String line;while((line=reader.readLine())!=null&&!line.isEmpty()){}if(respond){client.getOutputStream().write("HTTP/1.1 204 No Content\r\nContent-Length: 0\r\nConnection: close\r\n\r\n".getBytes(StandardCharsets.US_ASCII));client.getOutputStream().flush();}else Thread.sleep(500);}catch(Exception ignored){}});worker.setDaemon(true);worker.start();}
  URI uri(){return URI.create("http://probe.test:"+server.getLocalPort()+"/health");}
  void await() throws InterruptedException{worker.join(1000);assertFalse(worker.isAlive());}
  public void close() throws IOException{server.close();}
 }
}
