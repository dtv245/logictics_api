package com.company.logicstic.repository;

import com.company.logicstic.entity.SettlementLine;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface SettlementLineRepository extends JpaRepository<SettlementLine, UUID> {
    List<SettlementLine> findBySettlementIdOrderById(UUID settlementId);

    @Query(
            "SELECT l FROM SettlementLine l WHERE l.settlement.driver.id=:driver AND l.settlement.settlementType='ORIGINAL' AND l.settlement.status <> 'CANCELLED'")
    List<SettlementLine> findOriginalLinesByDriver(@Param("driver") UUID driver);
}
