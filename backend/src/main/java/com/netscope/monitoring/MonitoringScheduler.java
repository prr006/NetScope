package com.netscope.monitoring;

import com.netscope.model.MonitoredTarget;import com.netscope.repository.TargetRepository;
import lombok.extern.slf4j.Slf4j;import org.springframework.beans.factory.annotation.Value;import org.springframework.scheduling.annotation.Scheduled;import org.springframework.stereotype.Component;
import jakarta.annotation.PreDestroy;import java.time.Instant;import java.util.*;import java.util.concurrent.*;
@Component @Slf4j
public class MonitoringScheduler {
 private final TargetRepository targets;private final MonitorService monitor;private final ThreadPoolExecutor pool;private final Set<UUID> running=ConcurrentHashMap.newKeySet();
 public MonitoringScheduler(TargetRepository targets,MonitorService monitor,@Value("${netscope.monitoring.max-concurrency:12}") int concurrency){this.targets=targets;this.monitor=monitor;this.pool=new ThreadPoolExecutor(Math.max(1,concurrency),Math.max(1,concurrency),0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(128),r->{Thread t=new Thread(r,"netscope-check");t.setDaemon(true);return t;},new ThreadPoolExecutor.AbortPolicy());}
 @Scheduled(fixedDelayString="${netscope.monitoring.scheduler-delay-ms:5000}")
 public void schedule(){Instant now=Instant.now();for(MonitoredTarget target:targets.findEnabled()){Instant last=target.getLastCheckedAt();if(last==null||last.plusSeconds(target.getIntervalSeconds()).isBefore(now)){UUID id=target.getId();if(!running.add(id))continue;try{pool.execute(()->{try{monitor.check(id);}catch(Exception ex){log.warn("Monitoring run failed for target {}",id,ex);}finally{running.remove(id);}});}catch(RejectedExecutionException ex){running.remove(id);log.warn("Monitoring queue full; deferring target {}",id);}}}}
 @PreDestroy public void stop(){pool.shutdown();try{if(!pool.awaitTermination(10,TimeUnit.SECONDS))pool.shutdownNow();}catch(InterruptedException ex){pool.shutdownNow();Thread.currentThread().interrupt();}}
}
