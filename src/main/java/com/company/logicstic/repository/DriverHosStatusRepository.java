package com.company.logicstic.repository;

import com.company.logicstic.entity.DriverHosStatus;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DriverHosStatusRepository extends JpaRepository<DriverHosStatus, UUID> {
    Optional<DriverHosStatus> findByEmployee_Id(UUID employeeId);

    List<DriverHosStatus> findByEmployee_IdIn(Collection<UUID> employeeIds);
}
