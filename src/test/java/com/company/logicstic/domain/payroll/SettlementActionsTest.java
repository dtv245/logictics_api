package com.company.logicstic.domain.payroll;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

/** BIZ-04: the API publishes allowedActions from the same table the engine guards with. */
class SettlementActionsTest {

    @Test
    void allowedActionsPerStatusAreStableAndOrdered() {
        assertEquals(List.of("submitReview", "requireValidation"), SettlementActions.allowedFor("CALCULATED"));
        assertEquals(List.of("approve", "requireValidation"), SettlementActions.allowedFor("IN_REVIEW"));
        assertEquals(List.of("lock", "requireValidation"), SettlementActions.allowedFor("APPROVED"));
        assertEquals(
                List.of("resolveValidation", "requireValidation"), SettlementActions.allowedFor("VALIDATION_REQUIRED"));
        assertEquals(List.of("adjustments", "reversal"), SettlementActions.allowedFor("LOCKED"));
        assertEquals(List.of("adjustments", "reversal"), SettlementActions.allowedFor("PAYMENT_SCHEDULED"));
        assertEquals(List.of("adjustments", "reversal"), SettlementActions.allowedFor("PAID"));
        assertEquals(List.of(), SettlementActions.allowedFor("UNKNOWN"));
        assertEquals(List.of(), SettlementActions.allowedFor(null));
    }
}
