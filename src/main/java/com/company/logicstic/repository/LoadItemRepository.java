package com.company.logicstic.repository;

import java.util.List;
import java.util.UUID;

import com.company.logicstic.entity.LoadItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LoadItemRepository extends JpaRepository<LoadItem, UUID> {

    List<LoadItem> findByLoadIdOrderByLineNoAsc(UUID loadId);

    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("DELETE FROM LoadItem i WHERE i.load.id = :loadId")
    int deleteByLoadId(@Param("loadId") UUID loadId);
}
