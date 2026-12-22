package com.company.logicstic.repository;

import com.company.logicstic.entity.PayrollPaymentEvent;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PayrollPaymentEventRepository extends JpaRepository<PayrollPaymentEvent, UUID> {
    Optional<PayrollPaymentEvent> findBySourceTypeAndProviderKeyAndSourceKey(
            String source, String provider, String key);

    @Query("SELECT COUNT(e)>0 FROM PayrollPaymentEvent e WHERE e.resolvesEvent.id=:eventId AND e.status=:status")
    boolean hasAppliedResolution(@Param("eventId") UUID eventId, @Param("status") String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT e FROM PayrollPaymentEvent e WHERE e.id=:id")
    Optional<PayrollPaymentEvent> findByIdForUpdate(@Param("id") UUID id);

    @Query(
            "SELECT e FROM PayrollPaymentEvent e WHERE e.status='RECONCILIATION_REQUIRED' AND NOT EXISTS(SELECT r FROM PayrollPaymentEvent r WHERE r.resolvesEvent=e AND r.status='APPLIED') ORDER BY e.occurredAt DESC,e.id")
    Page<PayrollPaymentEvent> findOpenReconciliationCases(Pageable pageable);

    @Query(
            value =
                    "SELECT id FROM payroll_payment_events WHERE source_type='BANK' AND status='APPLIED' AND verification_json->>'transactionReference'=:reference",
            nativeQuery = true)
    Optional<UUID> findAppliedBankTransactionId(@Param("reference") String reference);

    @Query(
            "SELECT COUNT(e)>0 FROM PayrollPaymentEvent e WHERE e.payment.item.id=:item AND e.status='RECONCILIATION_REQUIRED' AND NOT EXISTS(SELECT r FROM PayrollPaymentEvent r WHERE r.resolvesEvent=e AND r.status='APPLIED')")
    boolean hasUnresolvedCase(@Param("item") UUID item);
}
