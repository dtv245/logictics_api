package com.company.logicstic.service.payroll.payment;

import com.company.logicstic.common.CurrencyGuard;
import com.company.logicstic.entity.DriverSettlement;
import com.company.logicstic.entity.PayrollPayment;
import com.company.logicstic.entity.PayrollRun;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.repository.DriverSettlementRepository;
import com.company.logicstic.repository.PayrollPaymentEventRepository;
import com.company.logicstic.repository.PayrollPaymentRepository;
import com.company.logicstic.repository.PayrollRunItemRepository;
import com.company.logicstic.service.payroll.PayrollReconciliationService;
import com.company.logicstic.service.payroll.PayrollRunCompletionService;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PayrollPaymentOutcomeService {
    private final PayrollPaymentRepository payments;
    private final PayrollRunItemRepository items;
    private final DriverSettlementRepository settlements;
    private final PayrollPaymentEventRepository events;
    private final PayrollReconciliationService reconciliation;
    private final PayrollRunCompletionService completion;
    private final Clock clock;

    public record Decision(String status, String reason, boolean apply) {}

    public Decision assess(
            PayrollPayment p, String provider, VerifiedPayrollPaymentEvent event, boolean bank, UUID resolvesEventId) {
        if (!bank && ("MANUAL".equals(p.getPaymentMethod()) || !Objects.equals(provider, p.getProviderKey()))) {
            return new Decision("REJECTED", "PAYMENT_PROVIDER_IDENTITY_MISMATCH", false);
        }
        if (!CurrencyGuard.canonical(p.getCurrency()).equals(CurrencyGuard.canonical(event.currency()))) {
            return new Decision("REJECTED", "PAYMENT_CURRENCY_MISMATCH", false);
        }
        if (event.amount() == null || event.amount().compareTo(p.getAmount()) != 0) {
            return new Decision("REJECTED", "PAYMENT_AMOUNT_MISMATCH", false);
        }
        if (p.getProviderReference() != null && !Objects.equals(p.getProviderReference(), event.providerReference())) {
            return new Decision("REJECTED", "PAYMENT_REFERENCE_MISMATCH", false);
        }
        if ("SUCCEEDED".equals(p.getStatus())) {
            return new Decision(
                    "SUCCEEDED".equals(event.outcome()) ? "DUPLICATE" : "RECONCILIATION_REQUIRED",
                    "SUCCEEDED".equals(event.outcome()) ? null : "PAYMENT_LATE_FAILURE_REQUIRES_RECONCILIATION",
                    false);
        }
        if ("FAILED".equals(p.getStatus()) && "FAILED".equals(event.outcome())) {
            return new Decision("DUPLICATE", null, false);
        }
        if ("FAILED".equals(p.getStatus()) || "CANCELLED".equals(p.getStatus())) {
            return new Decision("RECONCILIATION_REQUIRED", "PAYMENT_LATE_OUTCOME_REQUIRES_RECONCILIATION", false);
        }
        if (!Set.of("PROCESSING", "SUBMITTED").contains(p.getStatus())
                && !(bank && "SCHEDULED".equals(p.getStatus()))) {
            return new Decision("REJECTED", "PAYMENT_NOT_SUBMITTED", false);
        }
        if ("SUCCEEDED".equals(event.outcome())
                && events.hasUnresolvedCase(p.getItem().getId())
                && resolvesEventId == null) {
            return new Decision("RECONCILIATION_REQUIRED", "PAYMENT_CASE_UNRESOLVED", false);
        }
        return new Decision("APPLIED", null, true);
    }
    /** Called inside the same transaction after a matching immutable APPLIED evidence row has been inserted. */
    public void apply(
            PayrollPayment payment,
            PayrollRun run,
            VerifiedPayrollPaymentEvent event,
            UUID bankActor,
            String bankReference) {
        var item = items.findByIdForUpdate(payment.getItem().getId()).orElseThrow();
        reconciliation.requireFinalizable(run, items.findByPayrollRunIdOrderById(run.getId()));
        payment.setProviderReference(event.providerReference());
        payment.setStatus(event.outcome());
        if (bankActor != null) {
            payment.setReconciledBy(bankActor);
            payment.setReconciliationReference(bankReference);
            payment.setReconciledAt(now());
        }
        if ("SUCCEEDED".equals(event.outcome())) {
            boolean pending = "PAYMENT_PENDING".equals(item.getStatus());
            boolean manualBankRecovery = bankActor != null && "PAYMENT_FAILED".equals(item.getStatus());
            boolean alreadyPaid = bankActor != null && "PAID".equals(item.getStatus());
            if (!pending && !manualBankRecovery && !alreadyPaid) {
                throw new BadRequestException(
                        "PAYMENT_ITEM_NOT_PENDING",
                        "Successful evidence must match a pending, failed, or already paid item under explicit bank reconciliation");
            }
            payment.setSucceededAt(
                    event.occurredAt().withOffsetSameInstant(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS));
            payments.saveAndFlush(payment);
            if (!alreadyPaid) {
                item.setStatus("PAID");
                items.saveAndFlush(item);
                for (var id : item.getSettlements().stream()
                        .map(DriverSettlement::getId)
                        .sorted()
                        .toList()) {
                    var s = settlements.findByIdForUpdate(id).orElseThrow();
                    if (!"PAYMENT_SCHEDULED".equals(s.getStatus())) {
                        throw new BadRequestException(
                                "PAYMENT_SETTLEMENT_NOT_SCHEDULED", "Mapped settlement must be scheduled before paid");
                    }
                    s.setStatus("PAID");
                    s.setPaidAt(payment.getSucceededAt());
                    settlements.saveAndFlush(s);
                }
            }
            completion.completeIfReady(run, bankActor, bankActor == null ? "PAYMENT_PROVIDER" : "BANK_RECONCILIATION");
        } else {
            payment.setFailureCode("VERIFIED_PAYMENT_FAILURE");
            payment.setFailureMessage(
                    "Failure confirmed by " + (bankActor == null ? "provider" : "bank reconciliation"));
            payments.saveAndFlush(payment);
            if (!"PAID".equals(item.getStatus())) {
                item.setStatus("PAYMENT_FAILED");
                items.saveAndFlush(item);
            }
        }
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
    }
}
