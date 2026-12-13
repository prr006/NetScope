package com.netscope.monitoring;

import com.netscope.dto.*;import com.netscope.model.*;import com.netscope.repository.*;
import org.springframework.http.HttpStatus;import org.springframework.messaging.simp.SimpMessagingTemplate;import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.Transactional;import org.springframework.transaction.support.TransactionSynchronization;import org.springframework.transaction.support.TransactionSynchronizationManager;import org.springframework.web.server.ResponseStatusException;
import java.time.Instant;import java.util.*;
@Service
public class MonitoringResultWriter {
 private final TargetRepository targets;private final ResultRepository results;private final IncidentRepository incidents;private final SimpMessagingTemplate ws;
 public MonitoringResultWriter(TargetRepository targets,ResultRepository results,IncidentRepository incidents,SimpMessagingTemplate ws){this.targets=targets;this.results=results;this.incidents=incidents;this.ws=ws;}
 @Transactional public ResultDto record(UUID targetId,TargetStatus status,long responseMs,Integer httpStatus,String error,Instant checkedAt){
  MonitoredTarget target=targets.findById(targetId).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Target not found"));TargetStatus previous=target.getCurrentStatus();
  MonitoringResult result=new MonitoringResult();result.setTarget(target);result.setStatus(status);result.setResponseTimeMs(responseMs);result.setHttpStatus(httpStatus);result.setErrorMessage(error);result.setCheckedAt(checkedAt);results.save(result);
  target.setCurrentStatus(status);target.setLastCheckedAt(checkedAt);target.setLastResponseMs(responseMs);targets.save(target);
  List<Runnable> events=new ArrayList<>();ResultDto resultDto=ResultDto.from(result);events.add(()->ws.convertAndSend("/topic/results",resultDto));
  if(previous!=status){TargetDto targetDto=TargetDto.from(target);Map<String,Object> statusEvent=Map.of("targetId",target.getId(),"status",status,"previousStatus",previous,"at",checkedAt);events.add(()->ws.convertAndSend("/topic/targets",targetDto));events.add(()->ws.convertAndSend("/topic/status",statusEvent));}
  if((previous==TargetStatus.UP||previous==TargetStatus.UNKNOWN)&&status==TargetStatus.DOWN&&incidents.findFirstByTargetIdAndStatus(targetId,Incident.IncidentStatus.ACTIVE).isEmpty()){
   Incident incident=new Incident();incident.setTarget(target);incident.setStatus(Incident.IncidentStatus.ACTIVE);incident.setFailureReason(error==null?"Target is unavailable":error);incident.setStartedAt(checkedAt);incidents.save(incident);IncidentDto dto=IncidentDto.from(incident);events.add(()->ws.convertAndSend("/topic/incidents",Map.of("type","CREATED","incident",dto)));
  }
  if(status==TargetStatus.UP)incidents.findFirstByTargetIdAndStatus(targetId,Incident.IncidentStatus.ACTIVE).ifPresent(incident->{incident.setStatus(Incident.IncidentStatus.RESOLVED);incident.setResolvedAt(checkedAt);incidents.save(incident);IncidentDto dto=IncidentDto.from(incident);events.add(()->ws.convertAndSend("/topic/incidents",Map.of("type","RESOLVED","incident",dto)));});
  if(TransactionSynchronizationManager.isSynchronizationActive())TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){@Override public void afterCommit(){events.forEach(Runnable::run);}});else events.forEach(Runnable::run);
  return resultDto;
 }
}
