package com.company.logicstic.repository;

import com.company.logicstic.entity.PayPeriod;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PayPeriodRepository extends JpaRepository<PayPeriod, UUID> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT p FROM PayPeriod p WHERE p.id = :id")
    Optional<PayPeriod> findByIdForUpdate(@Param("id") UUID id);

    boolean existsByPeriodCode(String code);

    Page<PayPeriod> findAll(Pageable pageable);
}
