package com.company.logicstic.repository;

import com.company.logicstic.entity.AiLoadGapHistory;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AiLoadGapHistoryRepository extends JpaRepository<AiLoadGapHistory, UUID> {}
