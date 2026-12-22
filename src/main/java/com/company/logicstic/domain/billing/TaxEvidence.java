package com.company.logicstic.domain.billing;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Tax as accounting or an outside provider assessed it, in canonical currency and UTC. */
public record TaxEvidence(
        UUID assessmentId,
        UUID loadId,
        UUID customerId,
        String sourceType,
        String sourceReference,
        String jurisdiction,
        BigDecimal taxableBasis,
        BigDecimal taxAmount,
        String currency,
        String policyVersion,
        OffsetDateTime assessedAt,
        String assessedBy) {}
