package com.company.logicstic.repository;

import com.company.logicstic.entity.AttendanceAdjustmentStatus;
import com.company.logicstic.entity.DriverAttendanceAdjustment;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DriverAttendanceAdjustmentRepository extends JpaRepository<DriverAttendanceAdjustment, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT a FROM DriverAttendanceAdjustment a WHERE a.id = :id")
    Optional<DriverAttendanceAdjustment> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"employee", "shift"})
    List<DriverAttendanceAdjustment> findByShift_IdInOrderByRequestedAtDesc(Collection<UUID> shiftIds);

    @EntityGraph(attributePaths = {"employee", "shift"})
    Page<DriverAttendanceAdjustment> findByEmployee_Id(UUID employeeId, Pageable pageable);

    @EntityGraph(attributePaths = {"employee", "shift"})
    @Query("""
            SELECT a FROM DriverAttendanceAdjustment a
            WHERE (:status IS NULL OR a.status = :status)
              AND (:driverId IS NULL OR a.employee.id = :driverId)
            """)
    Page<DriverAttendanceAdjustment> search(
            @Param("status") AttendanceAdjustmentStatus status,
            @Param("driverId") UUID driverId,
            Pageable pageable);

    long countByEmployee_IdAndStatus(UUID employeeId, AttendanceAdjustmentStatus status);

    @Query("""
            SELECT a.employee.id, COUNT(a) FROM DriverAttendanceAdjustment a
            WHERE a.employee.id IN :employeeIds
              AND a.status = :status
            GROUP BY a.employee.id
            """)
    List<Object[]> countByEmployeeIdsAndStatus(
            @Param("employeeIds") Collection<UUID> employeeIds,
            @Param("status") AttendanceAdjustmentStatus status);
}
