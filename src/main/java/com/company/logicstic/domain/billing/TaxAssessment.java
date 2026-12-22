package com.company.logicstic.domain.billing;

import java.time.OffsetDateTime;
import java.util.UUID;

public record TaxAssessment(TaxEvidence assessment, UUID capturedBy, OffsetDateTime capturedAt, String inputHash) {}
