package com.company.logicstic.repository;

import com.company.logicstic.entity.AiDispatchDecision;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AiDispatchDecisionRepository extends JpaRepository<AiDispatchDecision, UUID> {

    List<AiDispatchDecision> findBySessionId(UUID sessionId);

    Page<AiDispatchDecision> findPageBySessionId(UUID sessionId, Pageable pageable);

    List<AiDispatchDecision> findByTenantIdAndStatus(String tenantId, String status);

    Page<AiDispatchDecision> findPageByTenantIdAndStatus(String tenantId, String status, Pageable pageable);

    List<AiDispatchDecision> findByLoadIdAndStatus(UUID loadId, String status);

    List<AiDispatchDecision> findByLoadIdAndStatusAndTenantId(UUID loadId, String status, String tenantId);

    List<AiDispatchDecision> findByLoadIdInAndStatusAndTenantId(java.util.Collection<UUID> loadIds, String status, String tenantId);

    Optional<AiDispatchDecision> findByIdAndTenantId(UUID id, String tenantId);

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @org.springframework.data.jpa.repository.QueryHints({
            @jakarta.persistence.QueryHint(name = "jakarta.persistence.lock.timeout", value = "3000")
    })
    @org.springframework.data.jpa.repository.Query("SELECT d FROM AiDispatchDecision d WHERE d.id = :id AND (:tenantId IS NULL OR d.tenantId = :tenantId)")
    Optional<AiDispatchDecision> findByIdAndTenantIdForUpdate(
            @org.springframework.data.repository.query.Param("id") UUID id,
            @org.springframework.data.repository.query.Param("tenantId") String tenantId);

    List<AiDispatchDecision> findBySessionIdAndStatus(UUID sessionId, String status);
}
