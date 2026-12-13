package com.netscope.repository;
import com.netscope.model.*;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.time.Instant;
import java.util.*;
public interface ResultRepository extends JpaRepository<MonitoringResult,UUID> {
 org.springframework.data.domain.Page<MonitoringResult> findByTargetIdAndCheckedAtAfterOrderByCheckedAtDesc(UUID id,Instant after,org.springframework.data.domain.Pageable pageable);
 List<MonitoringResult> findTop30ByTargetIdOrderByCheckedAtDesc(UUID id);
 @Query("select count(r) from MonitoringResult r where r.checkedAt >= :since and r.status=com.netscope.model.TargetStatus.UP") long countUpSince(@Param("since") Instant since);
 @Query("select count(r) from MonitoringResult r where r.checkedAt >= :since") long countSince(@Param("since") Instant since);
 @Query("select avg(r.responseTimeMs) from MonitoringResult r where r.checkedAt >= :since and r.status=com.netscope.model.TargetStatus.UP") Double averageResponseSince(@Param("since") Instant since);
 long countByStatus(TargetStatus status);
 List<MonitoringResult> findTop500ByCheckedAtAfterOrderByCheckedAtDesc(Instant since);
 List<MonitoringResult> findTop500ByTargetIdAndCheckedAtAfterOrderByCheckedAtDesc(UUID targetId,Instant since);
}
