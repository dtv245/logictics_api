package com.company.logicstic.repository;

import com.company.logicstic.entity.Invoice;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {

    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id=:id")
    java.util.Optional<Invoice> findByIdForUpdate(@Param("id") UUID id);

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"load", "customer", "employee"})
    @Query("""
            SELECT i FROM Invoice i
            WHERE (:status IS NULL OR i.status = :status)
              AND (:type IS NULL OR i.type = :type)
              AND (:customerId IS NULL OR i.customer.id = :customerId)
              AND (:invoicePurpose IS NULL OR i.invoicePurpose = :invoicePurpose)
              AND (:billingChainId IS NULL OR i.billingChainId = :billingChainId)
              AND (:ratingSnapshotId IS NULL OR i.ratingSnapshotId = :ratingSnapshotId)
            """)
    Page<Invoice> search(
            @Param("status") String status,
            @Param("type") String type,
            @Param("customerId") UUID customerId,
            @Param("invoicePurpose") String invoicePurpose,
            @Param("billingChainId") UUID billingChainId,
            @Param("ratingSnapshotId") UUID ratingSnapshotId,
            Pageable pageable
    );

    java.util.List<Invoice> findAllByLoadId(UUID loadId);

    java.util.List<Invoice> findByCustomerId(UUID customerId);

    boolean existsByCustomerId(UUID customerId);

    @Query("""
            SELECT i FROM Invoice i
            WHERE (CAST(:from AS string) IS NULL OR i.createdAt >= :from)
              AND (CAST(:to AS string) IS NULL OR i.createdAt < :to)
            """)
    java.util.List<Invoice> findByPeriod(
            @Param("from") java.time.OffsetDateTime from,
            @Param("to") java.time.OffsetDateTime to
    );

    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"customer"})
    @Query("""
            SELECT i FROM Invoice i
            WHERE (CAST(:from AS string) IS NULL OR i.createdAt >= :from)
              AND (CAST(:to AS string) IS NULL OR i.createdAt < :to)
            """)
    java.util.List<Invoice> findByPeriodWithCustomer(
            @Param("from") java.time.OffsetDateTime from,
            @Param("to") java.time.OffsetDateTime to
    );

    /**
     * Candidate receivables: invoices whose status can carry revenue. The
     * outstanding balance is still derived from settled payments, never from
     * this status.
     */
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths = {"customer"})
    @Query("""
            SELECT i FROM Invoice i
            WHERE UPPER(i.status) IN ('ISSUED', 'SENT', 'PARTIALLY_PAID', 'PAID')
            """)
    java.util.List<Invoice> findRevenueBearingWithCustomer();
}
