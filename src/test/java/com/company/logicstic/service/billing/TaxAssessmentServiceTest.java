package com.company.logicstic.service.billing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;

import com.company.logicstic.dto.invoice.TaxAssessmentRequest;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.TaxAssessmentRepository;
import com.company.logicstic.service.rating.CurrencyScaleProvider;
import com.company.logicstic.service.rating.RatingFingerprintService;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

class TaxAssessmentServiceTest {
    private final TaxAssessmentService service = new TaxAssessmentService(
            mock(TaxAssessmentRepository.class),
            mock(EmployeeRepository.class),
            mock(LoadRepository.class),
            new CurrencyScaleProvider(),
            new RatingFingerprintService(new ObjectMapper()),
            Clock.systemUTC());

    private TaxAssessmentRequest request(String currency, String tax, String source) {
        return new TaxAssessmentRequest(
                UUID.randomUUID(),
                UUID.randomUUID(),
                UUID.randomUUID(),
                source,
                "accounting assessment",
                "explicit jurisdiction",
                new BigDecimal("100"),
                new BigDecimal(tax),
                currency,
                null,
                OffsetDateTime.parse("2026-01-12T09:00:00+07:00"),
                "accounting assessor");
    }

    @Test
    void retainsZeroAssessedTaxAndOriginalAssessmentAudit() {
        var a = request("USD", "0", "ACCOUNTING");
        var validated = service.validate(a);
        assertEquals(BigDecimal.ZERO, validated.taxAmount());
        assertEquals(a.assessedAt().toInstant(), validated.assessedAt().toInstant());
        assertEquals(a.sourceReference(), validated.sourceReference());
        assertNull(validated.policyVersion());
    }

    @Test
    void currencyPrecisionIsNotGlobalTwoOrSilentlyRounded() {
        assertEquals(
                new BigDecimal("1.123"),
                service.validate(request("KWD", "1.123", "ACCOUNTING")).taxAmount());
        assertEquals(
                "INVALID_TAX_ASSESSMENT",
                assertThrows(ApiException.class, () -> service.validate(request("USD", "1.123", "ACCOUNTING")))
                        .getCode());
    }

    @Test
    void missingNegativeAndUnqualifiedAssessmentReject() {
        assertThrows(ApiException.class, () -> service.validate(null));
        assertThrows(ApiException.class, () -> service.validate(request("USD", "-1", "ACCOUNTING")));
        assertThrows(ApiException.class, () -> service.validate(request("USD", "1", "INTERNAL_DEFAULT_ENGINE")));
    }

    @Test
    void providerLabelNeverSubstitutesPersistedAccountingCaptureActor() {
        assertThrows(
                ApiException.class, () -> service.capture(request("USD", "1", "TRUSTED_EXTERNAL_TAX_PROVIDER"), null));
    }

    /** Stored rows keep this hash; a retried capture must still match them. */
    @Test
    void inputHashOfAGivenAssessmentNeverChanges() {
        var id = UUID.fromString("00000000-0000-0000-0000-000000000001");
        var validated = service.validate(new TaxAssessmentRequest(
                id,
                id,
                id,
                "ACCOUNTING",
                "source-1",
                "US-TX",
                new BigDecimal("100.00"),
                new BigDecimal("8.25"),
                "usd",
                null,
                OffsetDateTime.parse("2026-01-12T09:00:00+07:00"),
                "assessor"));

        assertEquals(
                "b22bff22ffa1739f2558a0084a043800ccaf2e0ddef23feebaa99ab620a34c63",
                new RatingFingerprintService(JsonMapper.builder().build()).hash(validated));
    }
}
