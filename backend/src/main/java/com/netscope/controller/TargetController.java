package com.netscope.controller;
import com.netscope.dto.*;import com.netscope.model.*;import com.netscope.service.TargetService;import com.netscope.monitoring.MonitorService;
import jakarta.validation.Valid;import org.springframework.data.domain.*;import org.springframework.web.bind.annotation.*;import java.util.*;
@RestController @RequestMapping("/api/targets")
public class TargetController {
 private final TargetService service;private final MonitorService monitor;
 public TargetController(TargetService service,MonitorService monitor){this.service=service;this.monitor=monitor;}
 @GetMapping public Page<TargetDto> list(@RequestParam(required=false) String q,@RequestParam(required=false) TargetType type,@RequestParam(required=false) TargetStatus status,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="name") String sort,@RequestParam(defaultValue="asc") String direction){
  String field=Set.of("name","lastResponseMs","lastCheckedAt","currentStatus","createdAt").contains(sort)?sort:"name";Sort.Direction d="desc".equalsIgnoreCase(direction)?Sort.Direction.DESC:Sort.Direction.ASC;return service.list(q,type,status,PageRequest.of(Math.max(page,0),Math.min(Math.max(size,1),100),Sort.by(d,field)));
 }
 @GetMapping("/{id}") public TargetDto get(@PathVariable UUID id){return service.get(id);}
 @PostMapping public TargetDto create(@Valid @RequestBody TargetRequest body){return service.create(body);}
 @PutMapping("/{id}") public TargetDto update(@PathVariable UUID id,@Valid @RequestBody TargetRequest body){return service.update(id,body);}
 @DeleteMapping("/{id}") @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT) public void delete(@PathVariable UUID id){service.delete(id);}
 @PatchMapping("/{id}/enabled") public TargetDto enabled(@PathVariable UUID id,@RequestBody Map<String,Boolean> body){if(body==null||body.get("enabled")==null)throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"enabled is required");return service.enabled(id,body.get("enabled"));}
 @PostMapping("/{id}/check") public ResultDto check(@PathVariable UUID id){return monitor.check(id);}
}
