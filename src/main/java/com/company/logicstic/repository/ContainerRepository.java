package com.company.logicstic.repository;

import com.company.logicstic.entity.Container;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface ContainerRepository extends JpaRepository<Container, UUID> {

    @EntityGraph(attributePaths = {"currentTerminal"})
    @Query("""
            SELECT c FROM Container c
            WHERE (:currentTerminalId IS NULL OR c.currentTerminal.id = :currentTerminalId)
            """)
    Page<Container> search(
            @Param("currentTerminalId") UUID currentTerminalId,
            Pageable pageable
    );
}
