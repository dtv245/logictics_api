package com.company.logicstic.repository;

import com.company.logicstic.entity.Invoice;
import jakarta.persistence.LockModeType;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface InvoiceRepository extends JpaRepository<Invoice, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Invoice i where i.id=:id")
    Optional<Invoice> findByIdForUpdate(@Param("id") UUID id);

    @EntityGraph(attributePaths = {"load", "customer", "employee"})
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
            Pageable pageable);

    List<Invoice> findAllByLoadId(UUID loadId);

    List<Invoice> findByCustomerId(UUID customerId);

    boolean existsByCustomerId(UUID customerId);

    @Query("""
            SELECT i FROM Invoice i
            WHERE (CAST(:from AS string) IS NULL OR i.createdAt >= :from)
              AND (CAST(:to AS string) IS NULL OR i.createdAt < :to)
            """)
    List<Invoice> findByPeriod(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    @EntityGraph(attributePaths = {"customer"})
    @Query("""
            SELECT i FROM Invoice i
            WHERE (CAST(:from AS string) IS NULL OR i.createdAt >= :from)
              AND (CAST(:to AS string) IS NULL OR i.createdAt < :to)
            """)
    List<Invoice> findByPeriodWithCustomer(@Param("from") OffsetDateTime from, @Param("to") OffsetDateTime to);

    /**
     * Candidate receivables: invoices whose status can carry revenue. The
     * outstanding balance is still derived from settled payments, never from
     * this status.
     */
    @EntityGraph(attributePaths = {"customer"})
    @Query("""
            SELECT i FROM Invoice i
            WHERE UPPER(i.status) IN ('ISSUED', 'SENT', 'PARTIALLY_PAID', 'PAID')
            """)
    List<Invoice> findRevenueBearingWithCustomer();
}
