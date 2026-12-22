package com.company.logicstic.repository;

import com.company.logicstic.entity.Payslip;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PayslipRepository extends JpaRepository<Payslip, UUID> {
    Optional<Payslip> findByItemId(UUID id);
}
