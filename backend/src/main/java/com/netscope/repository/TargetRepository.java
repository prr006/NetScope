package com.netscope.repository;
import com.netscope.model.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.*;
public interface TargetRepository extends JpaRepository<MonitoredTarget,UUID> {
 @Query("select t from MonitoredTarget t where (:q is null or lower(t.name) like lower(concat('%',:q,'%'))) and (:type is null or t.type=:type) and (:status is null or t.currentStatus=:status)")
 org.springframework.data.domain.Page<MonitoredTarget> search(@Param("q") String q,@Param("type") TargetType type,@Param("status") TargetStatus status,org.springframework.data.domain.Pageable page);
 @Query("select t from MonitoredTarget t where t.enabled=true") List<MonitoredTarget> findEnabled();
 long countByEnabledTrueAndCurrentStatus(TargetStatus status);
 boolean existsByUrl(String url);
 boolean existsByUrlAndIdNot(String url, java.util.UUID id);
 boolean existsByHostnameAndPort(String hostname, Integer port);
 boolean existsByHostnameAndPortAndIdNot(String hostname, Integer port, java.util.UUID id);
}
