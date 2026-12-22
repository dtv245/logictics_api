package com.company.logicstic.repository;

import com.company.logicstic.entity.Payment;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {

    @EntityGraph(attributePaths = "invoice")
    @Query("""
            SELECT p FROM Payment p
            WHERE (:status IS NULL OR p.status = :status)
              AND (:invoiceId IS NULL OR p.invoice.id = :invoiceId)
            """)
    Page<Payment> search(@Param("status") String status, @Param("invoiceId") UUID invoiceId, Pageable pageable);

    List<Payment> findByInvoiceId(UUID invoiceId);

    @Query("""
            SELECT p FROM Payment p
            WHERE p.invoice.customer.id = :customerId
            """)
    List<Payment> findByCustomerId(@Param("customerId") UUID customerId);

    Optional<Payment> findByIdempotencyKey(String idempotencyKey);

    @Query("""
            SELECT p FROM Payment p JOIN FETCH p.invoice i
            WHERE UPPER(i.status) IN ('ISSUED', 'SENT', 'PARTIALLY_PAID', 'PAID')
            """)
    List<Payment> findForRevenueBearingInvoices();
}
