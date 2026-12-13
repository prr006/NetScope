package com.netscope.monitoring;

import com.netscope.dto.ResultDto;import com.netscope.model.*;import com.netscope.service.*;
import org.springframework.beans.factory.annotation.Value;import org.springframework.http.HttpStatus;import org.springframework.stereotype.Service;import org.springframework.web.server.ResponseStatusException;
import java.net.*;import java.time.Instant;import java.util.*;import java.util.concurrent.ConcurrentHashMap;import java.util.concurrent.Semaphore;

@Service
public class MonitorService {
 private final TargetService targetService;private final NetworkSafety safety;private final PinnedHttpChecker httpChecker;private final MonitoringResultWriter writer;private final Semaphore capacity;private final Set<UUID> inProgress=ConcurrentHashMap.newKeySet();
 public MonitorService(TargetService ts,NetworkSafety safety,PinnedHttpChecker httpChecker,MonitoringResultWriter writer,@Value("${netscope.monitoring.max-concurrency:12}") int maxConcurrency){this.targetService=ts;this.safety=safety;this.httpChecker=httpChecker;this.writer=writer;this.capacity=new Semaphore(Math.max(1,maxConcurrency));}
 /** The network phase holds no database transaction; only the final write transaction touches the DB. */
 public ResultDto check(UUID id){
  if(!capacity.tryAcquire())throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,"Monitoring capacity is busy; retry shortly");
  if(!inProgress.add(id)){capacity.release();throw new ResponseStatusException(HttpStatus.CONFLICT,"A check is already running for this target");}
  try{
   MonitoredTarget target=targetService.require(id);Instant checkedAt=Instant.now();long start=System.nanoTime();Integer httpStatus=null;String failure=null;boolean up=false;
   try{
    if(target.getType()==TargetType.HTTP){URI uri=safety.validateUrl(target.getUrl());InetAddress address=safety.resolveAddresses(uri.getHost())[0];httpStatus=httpChecker.check(uri,address,target.getHttpMethod(),target.getConnectionTimeoutMs(),target.getRequestTimeoutMs());up=httpStatus>=target.getExpectedStatusMin()&&httpStatus<=target.getExpectedStatusMax();if(!up)failure="Unexpected HTTP status "+httpStatus;}
    else{InetAddress address=safety.resolveAddresses(target.getHostname())[0];try(Socket socket=new Socket()){socket.connect(new InetSocketAddress(address,target.getPort()),target.getConnectionTimeoutMs());up=true;}}
   }catch(Exception ex){failure=safeReason(ex);}
   long elapsed=Math.max(0,(System.nanoTime()-start)/1_000_000);TargetStatus status=up?TargetStatus.UP:TargetStatus.DOWN;
   return writer.record(id,status,elapsed,httpStatus,up?null:truncate(failure==null?"Target is unavailable":failure),checkedAt);
  }finally{inProgress.remove(id);capacity.release();}
 }
 private String safeReason(Exception e){if(e instanceof SocketTimeoutException)return "Connection timed out";if(e instanceof UnknownHostException)return "DNS lookup failed";if(e instanceof ConnectException)return "Connection refused or unreachable";if(e instanceof ResponseStatusException)return "Destination rejected by network safety policy";if(e instanceof InterruptedException){Thread.currentThread().interrupt();return "Check interrupted";}return "Connection failed ("+e.getClass().getSimpleName()+")";}
 private String truncate(String s){return s.length()>490?s.substring(0,490):s;}
}
