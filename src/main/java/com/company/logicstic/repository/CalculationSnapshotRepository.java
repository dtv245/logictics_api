package com.company.logicstic.repository;

import com.company.logicstic.entity.CalculationSnapshot;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CalculationSnapshotRepository extends JpaRepository<CalculationSnapshot, UUID> {}
