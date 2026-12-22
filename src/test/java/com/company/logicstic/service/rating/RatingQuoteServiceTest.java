package com.company.logicstic.service.rating;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.company.logicstic.domain.rating.RateMatchContext;
import com.company.logicstic.domain.rating.RateRule;
import com.company.logicstic.domain.rating.RatingMethod;
import com.company.logicstic.domain.rating.RatingMileageBasis;
import com.company.logicstic.domain.rating.RatingQuote;
import com.company.logicstic.dto.rating.RatingQuoteRequest;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.integration.routing.RoadRoutingProvider;
import com.company.logicstic.integration.routing.RoutingUnavailableException;
import com.company.logicstic.repository.CustomerRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class RatingQuoteServiceTest {
    private final CustomerRepository customers = mock(CustomerRepository.class);
    private final RateRuleResolver rules = mock(RateRuleResolver.class);
    private final RoadRoutingProvider routing = mock(RoadRoutingProvider.class);
    private final FuelIndexProvider indexes = mock(FuelIndexProvider.class);
    private final RatingV1Rounding rounding = new RatingV1Rounding(new CurrencyScaleProvider());
    private final RatingEngine engine = new RatingEngine(
            rounding, new FuelSurchargeCalculator(rounding, new FuelIndexSelector()), Clock.systemUTC());
    private final RatingQuoteService service = new RatingQuoteService(
            customers,
            rules,
            routing,
            indexes,
            engine,
            new RatingFingerprintService(JsonMapper.builder().build()));
    private final UUID customer = UUID.randomUUID();
    private final LocalDate pickup = LocalDate.of(2026, 12, 20);

    private RatingQuoteRequest request(String currency) {
        return new RatingQuoteRequest(
                customer, pickup, currency, null, null, null, null, null, null, 10.7769, 106.7009, 21.0285, 105.8542);
    }

    private RateRule rule(RatingMethod method, String rate, String minimum, String currency) {
        return new RateRule(
                UUID.randomUUID(),
                3,
                10,
                customer,
                null,
                null,
                null,
                null,
                null,
                null,
                currency,
                pickup,
                null,
                method,
                new BigDecimal(rate),
                method == RatingMethod.PER_MILE ? RatingMileageBasis.PLANNED_LOAD_MILES : null,
                minimum == null ? null : new BigDecimal(minimum),
                null,
                null,
                "RatingPolicyV1",
                1,
                UUID.randomUUID(),
                OffsetDateTime.now());
    }

    @BeforeEach
    void setUp() {
        when(customers.existsById(customer)).thenReturn(true);
        when(routing.name()).thenReturn("osrm");
    }

    @Test
    void perMileQuoteUsesServerRouteDistanceAndPublishedRule() {
        var r = rule(RatingMethod.PER_MILE, "20000", null, "VND");
        when(rules.resolve(any())).thenReturn(r);
        when(routing.route(any(), any())).thenReturn(new RoadRoutingProvider.RouteLeg(160934.4, 7200));
        var quote = service.quote(request("vnd"), "trace");
        assertEquals(RatingQuote.ESTIMATE, quote.quoteKind());
        assertEquals(new BigDecimal("100.000"), quote.route().eligibleMiles());
        assertEquals(new BigDecimal("2000000"), quote.subtotal());
        assertEquals("VND", quote.currency());
        assertEquals(0, quote.currencyScale());
        assertEquals(r.ruleId(), quote.ruleId());
        assertEquals(3, quote.ruleVersion());
        assertEquals(pickup, quote.pricingDate());
        assertEquals("LINEHAUL", quote.lines().getFirst().componentType());
        assertNotNull(quote.inputHash());
        assertNotNull(quote.resultHash());
    }

    @Test
    void pricingDateComesFromRequestedPickupDate() {
        when(rules.resolve(any())).thenAnswer(inv -> {
            RateMatchContext c = inv.getArgument(0);
            assertEquals(pickup, c.pricingDate());
            assertEquals(customer, c.customerId());
            assertEquals("VND", c.currency());
            return rule(RatingMethod.FLAT, "1500000", null, "VND");
        });
        assertEquals(
                new BigDecimal("1500000"),
                service.quote(request("VND"), "trace").subtotal());
    }

    @Test
    void flatQuoteDoesNotCallRouting() {
        when(rules.resolve(any())).thenReturn(rule(RatingMethod.FLAT, "1500000", null, "VND"));
        var quote = service.quote(request("VND"), "trace");
        assertNull(quote.route());
        verify(routing, never()).route(any(), any());
    }

    @Test
    void minimumChargeApplies() {
        when(rules.resolve(any())).thenReturn(rule(RatingMethod.PER_MILE, "1000", "800000", "VND"));
        when(routing.route(any(), any())).thenReturn(new RoadRoutingProvider.RouteLeg(16093.44, 900));
        assertEquals(
                new BigDecimal("800000"), service.quote(request("VND"), "trace").subtotal());
    }

    @Test
    void missingRuleIsReportedNotZero() {
        when(rules.resolve(any()))
                .thenThrow(new BadRequestException("RATE_RULE_NOT_FOUND", "No effective matching rate rule"));
        assertEquals(
                "RATE_RULE_NOT_FOUND",
                assertThrows(BadRequestException.class, () -> service.quote(request("VND"), "trace"))
                        .getCode());
    }

    @Test
    void unknownCustomerIsRejected() {
        when(customers.existsById(customer)).thenReturn(false);
        assertEquals(
                "RATING_VALIDATION_REQUIRED",
                assertThrows(BadRequestException.class, () -> service.quote(request("VND"), "trace"))
                        .getCode());
        verifyNoInteractions(rules);
    }

    @Test
    void routingOutageIsServiceUnavailable() {
        when(rules.resolve(any())).thenReturn(rule(RatingMethod.PER_MILE, "20000", null, "VND"));
        when(routing.route(any(), any()))
                .thenThrow(new RoutingUnavailableException(RoutingUnavailableException.Reason.NOT_CONFIGURED, "none"));
        var ex = assertThrows(ApiException.class, () -> service.quote(request("VND"), "trace"));
        assertEquals("QUOTE_ROUTING_UNAVAILABLE", ex.getCode());
    }

    @Test
    void sameInputsGiveSameResultHash() {
        when(rules.resolve(any())).thenReturn(rule(RatingMethod.FLAT, "1500000", null, "VND"));
        var a = service.quote(request("VND"), "a");
        var b = service.quote(request("VND"), "b");
        assertEquals(a.resultHash(), b.resultHash());
    }
}
