package com.company.logicstic.repository;

import com.company.logicstic.entity.AttendanceShiftStatus;
import com.company.logicstic.entity.DriverAttendanceShift;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface DriverAttendanceShiftRepository extends JpaRepository<DriverAttendanceShift, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT s FROM DriverAttendanceShift s
            WHERE s.employee.id = :employeeId
              AND s.status IN :statuses
            ORDER BY s.checkInAt DESC
            """)
    List<DriverAttendanceShift> findActiveForUpdate(
            @Param("employeeId") UUID employeeId,
            @Param("statuses") Collection<AttendanceShiftStatus> statuses);

    Optional<DriverAttendanceShift> findFirstByEmployee_IdAndStatusInOrderByCheckInAtDesc(
            UUID employeeId, Collection<AttendanceShiftStatus> statuses);

    @EntityGraph(attributePaths = {"truck", "trip"})
    Optional<DriverAttendanceShift> findByIdAndEmployee_Id(UUID id, UUID employeeId);

    @EntityGraph(attributePaths = {"truck", "trip"})
    @Query("""
            SELECT s FROM DriverAttendanceShift s
            WHERE s.employee.id = :employeeId
              AND s.workDate BETWEEN :fromDate AND :toDate
              AND s.status <> :excludedStatus
            ORDER BY s.workDate ASC, s.checkInAt ASC
            """)
    List<DriverAttendanceShift> findTimeline(
            @Param("employeeId") UUID employeeId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("excludedStatus") AttendanceShiftStatus excludedStatus);

    @EntityGraph(attributePaths = {"truck", "trip"})
    @Query("""
            SELECT s FROM DriverAttendanceShift s
            WHERE s.employee.id = :employeeId
              AND s.status <> :excludedStatus
              AND s.checkInAt < :end
              AND (s.checkOutAt IS NULL OR s.checkOutAt > :start)
              AND (:excludeId IS NULL OR s.id <> :excludeId)
            """)
    List<DriverAttendanceShift> findOverlapping(
            @Param("employeeId") UUID employeeId,
            @Param("start") OffsetDateTime start,
            @Param("end") OffsetDateTime end,
            @Param("excludeId") UUID excludeId,
            @Param("excludedStatus") AttendanceShiftStatus excludedStatus);

    @Query("""
            SELECT s FROM DriverAttendanceShift s
            WHERE s.employee.id IN :employeeIds
              AND s.workDate BETWEEN :fromDate AND :toDate
              AND s.status <> :excludedStatus
            ORDER BY s.checkInAt ASC
            """)
    List<DriverAttendanceShift> findByEmployeeIdsAndWorkDateBetween(
            @Param("employeeIds") Collection<UUID> employeeIds,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate,
            @Param("excludedStatus") AttendanceShiftStatus excludedStatus);

    @Query("""
            SELECT s FROM DriverAttendanceShift s
            WHERE s.employee.id IN :employeeIds
              AND s.status IN :statuses
            """)
    List<DriverAttendanceShift> findActiveByEmployeeIds(
            @Param("employeeIds") Collection<UUID> employeeIds,
            @Param("statuses") Collection<AttendanceShiftStatus> statuses);
}
