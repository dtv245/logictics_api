package com.company.logicstic.repository;

import com.company.logicstic.entity.DriverAttendanceAdjustment;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DriverAttendanceAdjustmentRepository extends JpaRepository<DriverAttendanceAdjustment, UUID> {

    @EntityGraph(attributePaths = {"employee", "shift"})
    List<DriverAttendanceAdjustment> findByShift_IdInOrderByRequestedAtDesc(Collection<UUID> shiftIds);
}
