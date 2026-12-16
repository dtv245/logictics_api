package com.company.logicstic.repository;

import com.company.logicstic.entity.DriverAttendanceBreak;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DriverAttendanceBreakRepository extends JpaRepository<DriverAttendanceBreak, UUID> {

    List<DriverAttendanceBreak> findByShift_IdOrderByStartedAtAsc(UUID shiftId);

    List<DriverAttendanceBreak> findByShift_IdInOrderByStartedAtAsc(Collection<UUID> shiftIds);

    Optional<DriverAttendanceBreak> findFirstByShift_IdAndEndedAtIsNullOrderByStartedAtDesc(UUID shiftId);
}
