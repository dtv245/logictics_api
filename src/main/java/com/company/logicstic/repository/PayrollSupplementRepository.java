package com.company.logicstic.repository;

import com.company.logicstic.entity.PayrollSupplement;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PayrollSupplementRepository extends JpaRepository<PayrollSupplement, UUID> {}
