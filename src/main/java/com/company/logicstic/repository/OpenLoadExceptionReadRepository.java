package com.company.logicstic.repository;

import com.company.logicstic.entity.LoadException;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Batch read of unresolved exceptions for the loads on a single risk page. */
public interface OpenLoadExceptionReadRepository extends Repository<LoadException, UUID> {

    @Query("""
            SELECT e FROM LoadException e
            WHERE e.load.id IN :loadIds AND e.resolvedAt IS NULL
            ORDER BY e.occurredAt DESC, e.id ASC
            """)
    List<LoadException> findOpenByLoadIds(@Param("loadIds") List<UUID> loadIds);
}
