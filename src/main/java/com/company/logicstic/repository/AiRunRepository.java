package com.company.logicstic.repository;

import com.company.logicstic.entity.AiRun;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface AiRunRepository extends JpaRepository<AiRun, UUID> {

    @Query("""
        SELECT r FROM AiRun r
        WHERE r.tenantId = :tenantId
          AND (:loadId IS NULL OR r.loadId = :loadId)
          AND (:runType IS NULL OR r.runType = :runType)
          AND (:status IS NULL OR r.status = :status)
        ORDER BY r.createdAt DESC
    """)
    Page<AiRun> searchRuns(
            @Param("tenantId") String tenantId,
            @Param("loadId") UUID loadId,
            @Param("runType") String runType,
            @Param("status") String status,
            Pageable pageable);

    /** Latest run of one type for each of the given loads (ties on createdAt may return several rows for a load). */
    @Query("""
        SELECT r FROM AiRun r
        WHERE r.tenantId = :tenantId AND r.runType = :runType AND r.loadId IN :loadIds
          AND r.createdAt = (SELECT MAX(r2.createdAt) FROM AiRun r2
                             WHERE r2.tenantId = r.tenantId AND r2.runType = r.runType AND r2.loadId = r.loadId)
        """)
    List<AiRun> findLatestRunsForLoads(
            @Param("tenantId") String tenantId,
            @Param("loadIds") Collection<UUID> loadIds,
            @Param("runType") String runType);
}
