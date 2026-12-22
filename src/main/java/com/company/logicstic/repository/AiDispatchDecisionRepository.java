package com.company.logicstic.repository;

import com.company.logicstic.entity.AiDispatchDecision;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface AiDispatchDecisionRepository extends JpaRepository<AiDispatchDecision, UUID> {

    Page<AiDispatchDecision> findPageBySessionId(UUID sessionId, Pageable pageable);

    List<AiDispatchDecision> findByTenantIdAndStatus(String tenantId, String status);

    Page<AiDispatchDecision> findPageByTenantIdAndStatus(String tenantId, String status, Pageable pageable);

    List<AiDispatchDecision> findByLoadIdAndStatusAndTenantId(UUID loadId, String status, String tenantId);

    List<AiDispatchDecision> findByLoadIdInAndStatusAndTenantId(
            Collection<UUID> loadIds, String status, String tenantId);

    Optional<AiDispatchDecision> findByIdAndTenantId(UUID id, String tenantId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints({@QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000")})
    @Query("SELECT d FROM AiDispatchDecision d WHERE d.id = :id AND (:tenantId IS NULL OR d.tenantId = :tenantId)")
    Optional<AiDispatchDecision> findByIdAndTenantIdForUpdate(@Param("id") UUID id, @Param("tenantId") String tenantId);

    List<AiDispatchDecision> findBySessionIdAndStatus(UUID sessionId, String status);
}
