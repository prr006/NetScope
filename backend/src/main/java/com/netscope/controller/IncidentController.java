package com.netscope.controller;
import com.netscope.dto.IncidentDto;import com.netscope.model.Incident;import com.netscope.repository.IncidentRepository;
import org.springframework.data.domain.*;import org.springframework.web.bind.annotation.*;import org.springframework.transaction.annotation.Transactional;import java.util.*;
@RestController @RequestMapping("/api/incidents") @Transactional(readOnly=true)
public class IncidentController {
 private final IncidentRepository repo;public IncidentController(IncidentRepository repo){this.repo=repo;}
 @GetMapping public Page<IncidentDto> list(@RequestParam(required=false) Incident.IncidentStatus status,@RequestParam(required=false) UUID targetId,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){Pageable p=PageRequest.of(Math.max(0,page),Math.min(Math.max(1,size),100),Sort.by(Sort.Direction.DESC,"startedAt"));Page<Incident> found=targetId!=null?repo.findByTargetId(targetId,p):status!=null?repo.findByStatus(status,p):repo.findAll(p);return found.map(IncidentDto::from);}
 @GetMapping("/{id}") public IncidentDto get(@PathVariable UUID id){return repo.findById(id).map(IncidentDto::from).orElseThrow(()->new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.NOT_FOUND,"Incident not found"));}
 @GetMapping("/target/{targetId}") public Page<IncidentDto> byTarget(@PathVariable UUID targetId,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return repo.findByTargetId(targetId,PageRequest.of(Math.max(0,page),Math.min(Math.max(1,size),100),Sort.by(Sort.Direction.DESC,"startedAt"))).map(IncidentDto::from);}
}
