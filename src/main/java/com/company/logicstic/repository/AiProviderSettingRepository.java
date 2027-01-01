package com.company.logicstic.repository;

import com.company.logicstic.entity.AiProviderSetting;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AiProviderSettingRepository extends JpaRepository<AiProviderSetting, UUID> {

    List<AiProviderSetting> findByTenantId(String tenantId);

    Optional<AiProviderSetting> findByTenantIdAndProvider(String tenantId, String provider);

    Optional<AiProviderSetting> findByTenantIdAndActiveTrue(String tenantId);

    /** Runs before another provider is switched on, so the one-active-row index is never broken mid-way. */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE AiProviderSetting s SET s.active = false WHERE s.tenantId = :tenantId AND s.active = true")
    void deactivateAll(@Param("tenantId") String tenantId);
}
