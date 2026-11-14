package com.company.logicstic.repository;

import com.company.logicstic.entity.Payment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = "invoice")
    @Query("""
            SELECT p FROM Payment p
            WHERE (:status IS NULL OR p.status = :status)
              AND (:invoiceId IS NULL OR p.invoice.id = :invoiceId)
            """)
    Page<Payment> search(
            @Param("status") String status,
            @Param("invoiceId") UUID invoiceId,
            Pageable pageable
    );

    java.util.List<Payment> findByInvoiceId(UUID invoiceId);

    @Query("""
            SELECT p FROM Payment p
            WHERE p.invoice.customer.id = :customerId
            """)
    java.util.List<Payment> findByCustomerId(@Param("customerId") UUID customerId);

    java.util.Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    @Query("""
            SELECT p FROM Payment p JOIN FETCH p.invoice i
            WHERE UPPER(i.status) IN ('ISSUED', 'SENT', 'PARTIALLY_PAID', 'PAID')
            """)
    java.util.List<Payment> findForRevenueBearingInvoices();
}
