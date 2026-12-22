package com.company.logicstic.repository;

import com.company.logicstic.entity.AiLoadGapHistory;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.UUID;

@Repository
public interface AiLoadGapHistoryRepository extends JpaRepository<AiLoadGapHistory, UUID> {
}
