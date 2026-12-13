package com.netscope.service;

import com.netscope.dto.*;import com.netscope.model.*;import com.netscope.repository.*;
import org.springframework.data.domain.*;import org.springframework.http.HttpStatus;import org.springframework.stereotype.Service;import org.springframework.transaction.annotation.Transactional;import org.springframework.web.server.ResponseStatusException;
import java.util.*;

@Service @Transactional
public class TargetService {
 private final TargetRepository targets; private final NetworkSafety safety;
 public TargetService(TargetRepository targets,NetworkSafety safety){this.targets=targets;this.safety=safety;}
 public Page<TargetDto> list(String q,TargetType type,TargetStatus status,Pageable pageable){return targets.search(q==null||q.isBlank()?null:q.trim(),type,status,pageable).map(TargetDto::from);}
 @Transactional(readOnly=true) public TargetDto get(UUID id){return TargetDto.from(require(id));}
 public TargetDto create(TargetRequest r){MonitoredTarget t=new MonitoredTarget();apply(t,r);return TargetDto.from(targets.save(t));}
 public TargetDto update(UUID id,TargetRequest r){MonitoredTarget t=require(id);apply(t,r);return TargetDto.from(t);}
 public TargetDto enabled(UUID id,boolean enabled){MonitoredTarget t=require(id);t.setEnabled(enabled);return TargetDto.from(t);}
 public void delete(UUID id){targets.delete(require(id));}
 public MonitoredTarget require(UUID id){return targets.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Target not found"));}
 private void apply(MonitoredTarget t,TargetRequest r){
  String canonicalUrl=null,canonicalHost=null;
  if(r.type()==TargetType.HTTP){if(r.url()==null||r.url().isBlank()||r.hostname()!=null||r.port()!=null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"HTTP targets require a URL only");canonicalUrl=safety.validateUrl(r.url()).toASCIIString();boolean duplicate=t.getId()==null?targets.existsByUrl(canonicalUrl):targets.existsByUrlAndIdNot(canonicalUrl,t.getId());if(duplicate)throw new ResponseStatusException(HttpStatus.CONFLICT,"An HTTP target with this URL already exists");}
  else if(r.hostname()==null||r.hostname().isBlank()||r.port()==null||r.url()!=null)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"TCP targets require a hostname and port only"); else {safety.validateHost(r.hostname().trim());canonicalHost=r.hostname().trim().toLowerCase(Locale.ROOT);if(canonicalHost.endsWith("."))canonicalHost=canonicalHost.substring(0,canonicalHost.length()-1);boolean duplicate=t.getId()==null?targets.existsByHostnameAndPort(canonicalHost,r.port()):targets.existsByHostnameAndPortAndIdNot(canonicalHost,r.port(),t.getId());if(duplicate)throw new ResponseStatusException(HttpStatus.CONFLICT,"A TCP target with this host and port already exists");}
  int c=r.connectionTimeoutMs()==null?3000:r.connectionTimeoutMs(), req=r.requestTimeoutMs()==null?8000:r.requestTimeoutMs(), interval=r.intervalSeconds()==null?60:r.intervalSeconds();
  int min=r.expectedStatusMin()==null?200:r.expectedStatusMin(),max=r.expectedStatusMax()==null?399:r.expectedStatusMax();
  if(min>max)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Expected status minimum must not exceed maximum");
  t.setName(r.name().trim());t.setType(r.type());t.setUrl(canonicalUrl);t.setHostname(canonicalHost);t.setPort(r.type()==TargetType.TCP?r.port():null);
  t.setHttpMethod(r.httpMethod()==null?"GET":r.httpMethod());t.setExpectedStatusMin(min);t.setExpectedStatusMax(max);t.setConnectionTimeoutMs(c);t.setRequestTimeoutMs(req);t.setIntervalSeconds(interval);if(r.enabled()!=null)t.setEnabled(r.enabled());
 }
}
