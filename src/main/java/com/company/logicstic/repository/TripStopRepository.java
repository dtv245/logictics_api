package com.company.logicstic.repository;

import com.company.logicstic.entity.TripStop;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TripStopRepository extends JpaRepository<TripStop, UUID> {

    /** The trip's plan: its stops in driving order, each with its load. */
    @EntityGraph(attributePaths = "load")
    List<TripStop> findByTripIdOrderByOrderAsc(UUID tripId);

    boolean existsByTripId(UUID tripId);

    @EntityGraph(attributePaths = {"trip", "load"})
    Page<TripStop> findPageByTripId(UUID tripId, Pageable pageable);

    List<TripStop> findByLoadId(UUID loadId);

    @EntityGraph(attributePaths = {"trip", "load"})
    List<TripStop> findWithTripByLoadIdOrderByOrderAsc(UUID loadId);
}
