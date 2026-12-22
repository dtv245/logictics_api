package com.company.logicstic.repository;

import com.company.logicstic.entity.DriverHosStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DriverHosStatusRepository extends JpaRepository<DriverHosStatus, UUID> {
    Optional<DriverHosStatus> findByEmployee_Id(UUID employeeId);

    java.util.List<DriverHosStatus> findByEmployee_IdIn(java.util.Collection<UUID> employeeIds);
}
