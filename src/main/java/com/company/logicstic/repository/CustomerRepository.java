package com.company.logicstic.repository;

import com.company.logicstic.entity.Customer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface CustomerRepository extends JpaRepository<Customer, UUID> {

    @Query("""
            SELECT c FROM Customer c
            WHERE (:search IS NULL
                   OR LOWER(c.name) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR LOWER(c.email) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR LOWER(c.phone) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR LOWER(c.taxId) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR LOWER(c.code) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR LOWER(c.contactName) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')))
              AND (:status IS NULL OR c.status = :status)
            """)
    Page<Customer> search(
            @Param("search") String search,
            @Param("status") String status,
            Pageable pageable
    );

    long countByStatusIgnoreCase(String status);

    boolean existsByCode(String code);

    boolean existsByCodeAndIdNot(String code, UUID id);
}
