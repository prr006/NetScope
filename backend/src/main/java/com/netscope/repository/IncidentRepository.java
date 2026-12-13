package com.netscope.repository;
import com.netscope.model.Incident;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;
public interface IncidentRepository extends JpaRepository<Incident,UUID> {
 Optional<Incident> findFirstByTargetIdAndStatus(UUID targetId,Incident.IncidentStatus status);
 org.springframework.data.domain.Page<Incident> findByStatus(Incident.IncidentStatus status,org.springframework.data.domain.Pageable pageable);
 org.springframework.data.domain.Page<Incident> findByTargetId(UUID targetId,org.springframework.data.domain.Pageable pageable);
 long countByStatus(Incident.IncidentStatus status);
 List<Incident> findTop10ByOrderByStartedAtDesc();
}
