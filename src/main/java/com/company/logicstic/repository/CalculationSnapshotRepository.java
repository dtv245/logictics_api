package com.company.logicstic.repository;

import java.util.UUID;

import com.company.logicstic.entity.CalculationSnapshot;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CalculationSnapshotRepository extends JpaRepository<CalculationSnapshot, UUID> {
}
