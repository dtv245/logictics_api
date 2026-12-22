package com.company.logicstic.service.rating;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.company.logicstic.domain.rating.RatingMethod;
import com.company.logicstic.domain.rating.RatingQuote;
import com.company.logicstic.dto.load.CreateLoadRequest;
import com.company.logicstic.dto.load.LoadPricingProvenance;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.repository.EmployeeRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

class LoadPricingGuardTest {
    private final RatingQuoteService quotes = mock(RatingQuoteService.class);
    private final EmployeeRepository employees = mock(EmployeeRepository.class);
    private final UUID employeeId = UUID.randomUUID();
    private final LocalDate date = LocalDate.of(2026, 12, 20);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private void login(String role) {
        SecurityContextHolder.getContext()
                .setAuthentication(new UsernamePasswordAuthenticationToken(
                        "user@example.test", "n/a", List.of(new SimpleGrantedAuthority("ROLE_" + role))));
        var employee = mock(Employee.class);
        when(employee.getId()).thenReturn(employeeId);
        when(employees.findByEmail("user@example.test")).thenReturn(Optional.of(employee));
    }

    private LoadPricingGuard guard(boolean required) {
        return new LoadPricingGuard(quotes, employees, required);
    }

    private CreateLoadRequest request(String amount, LoadPricingProvenance pricing) {
        var base = new CreateLoadRequest(
                "Load",
                "STANDARD",
                "draft",
                10.0,
                false,
                UUID.randomUUID(),
                null,
                null,
                "MANUAL",
                null,
                null,
                null,
                false,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                new BigDecimal(amount),
                "VND",
                "1 Lê Lợi",
                null,
                "Hồ Chí Minh",
                "Hồ Chí Minh",
                "700000",
                "Việt Nam",
                10.77,
                106.70,
                "2 Tràng Tiền",
                null,
                "Hà Nội",
                "Hà Nội",
                "100000",
                "Việt Nam",
                21.02,
                105.85,
                null,
                null,
                null,
                null);
        return new CreateLoadRequest(
                base.name(),
                base.type(),
                base.status(),
                base.distance(),
                base.isInProximity(),
                base.customerId(),
                null,
                null,
                base.source(),
                null,
                null,
                null,
                false,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                base.deliveryCostAmount(),
                base.deliveryCostCurrency(),
                base.originAddressLine1(),
                null,
                base.originAddressCity(),
                base.originAddressState(),
                base.originAddressZipCode(),
                base.originAddressCountry(),
                base.originLocationLatitude(),
                base.originLocationLongitude(),
                base.destinationAddressLine1(),
                null,
                base.destinationAddressCity(),
                base.destinationAddressState(),
                base.destinationAddressZipCode(),
                base.destinationAddressCountry(),
                base.destinationLocationLatitude(),
                base.destinationLocationLongitude(),
                null,
                null,
                null,
                null,
                pricing);
    }

    private RatingQuote quote(String subtotal, String hash) {
        return new RatingQuote(
                RatingQuote.ESTIMATE,
                UUID.randomUUID(),
                2,
                RatingMethod.FLAT,
                new BigDecimal(subtotal),
                null,
                null,
                date,
                null,
                List.of(),
                new BigDecimal(subtotal),
                "VND",
                0,
                "NOT_INCLUDED_SEPARATE_POLICY",
                "RatingPolicyV1",
                1,
                Instant.now(),
                "in",
                hash);
    }

    @Test
    void quotedPriceIsRecomputedOnTheServerAndAccepted() {
        login("DISPATCHER");
        when(quotes.quote(any(), any())).thenReturn(quote("1500000", "h1"));
        var d = guard(false)
                .verify(request("1500000", new LoadPricingProvenance("QUOTE", "in", "h1", null, date)), "t");
        assertEquals(LoadPricingGuard.QUOTE, d.source());
        assertEquals(new BigDecimal("1500000"), d.quote().subtotal());
        assertEquals(employeeId, d.actorId());
        verify(quotes)
                .quote(
                        argThat(r -> r.pickupDate().equals(date)
                                && "STANDARD".equals(r.service())
                                && r.currency().equals("VND")
                                && r.originLatitude() == 10.77),
                        any());
    }

    @Test
    void tamperedAmountIsRejected() {
        login("DISPATCHER");
        when(quotes.quote(any(), any())).thenReturn(quote("1500000", "h1"));
        var ex = assertThrows(
                ApiException.class,
                () -> guard(false)
                        .verify(request("1", new LoadPricingProvenance("QUOTE", "in", "h1", null, date)), "t"));
        assertEquals("LOAD_QUOTE_CHANGED", ex.getCode());
    }

    @Test
    void changedQuoteIsRejected() {
        login("ACCOUNTANT");
        when(quotes.quote(any(), any())).thenReturn(quote("1500000", "h2"));
        var ex = assertThrows(
                ApiException.class,
                () -> guard(false)
                        .verify(request("1500000", new LoadPricingProvenance("QUOTE", "in", "h1", null, date)), "t"));
        assertEquals("LOAD_QUOTE_CHANGED", ex.getCode());
    }

    @Test
    void quoteNeedsItsPricingDate() {
        login("DISPATCHER");
        assertEquals(
                "LOAD_PRICING_DATE_REQUIRED",
                assertThrows(
                                BadRequestException.class,
                                () -> guard(false)
                                        .verify(
                                                request(
                                                        "1",
                                                        new LoadPricingProvenance("QUOTE", "in", "h1", null, null)),
                                                "t"))
                        .getCode());
    }

    @Test
    void dispatcherCannotSetAManualPrice() {
        login("DISPATCHER");
        var ex = assertThrows(
                ApiException.class,
                () -> guard(false)
                        .verify(request("900000", new LoadPricingProvenance("MANUAL", null, null, "deal", date)), "t"));
        assertEquals("LOAD_PRICE_OVERRIDE_FORBIDDEN", ex.getCode());
        verifyNoInteractions(quotes);
    }

    @Test
    void manualPriceNeedsAReason() {
        login("ACCOUNTANT");
        assertEquals(
                "LOAD_PRICE_OVERRIDE_REASON_REQUIRED",
                assertThrows(
                                BadRequestException.class,
                                () -> guard(false)
                                        .verify(
                                                request(
                                                        "900000",
                                                        new LoadPricingProvenance("MANUAL", null, null, "  ", date)),
                                                "t"))
                        .getCode());
    }

    @Test
    void manualPriceKeepsTheQuotedPriceForAudit() {
        login("ACCOUNTANT");
        when(quotes.quote(any(), any())).thenReturn(quote("1500000", "h1"));
        var d = guard(false)
                .verify(
                        request("900000", new LoadPricingProvenance("MANUAL", null, null, " Hợp đồng khung ", date)),
                        "t");
        assertEquals(LoadPricingGuard.MANUAL, d.source());
        assertEquals("Hợp đồng khung", d.reason());
        assertEquals(new BigDecimal("900000"), d.finalAmount());
        assertEquals(new BigDecimal("1500000"), d.quote().subtotal());
    }

    @Test
    void manualPriceStillWorksWithoutARateRule() {
        login("ADMIN");
        when(quotes.quote(any(), any())).thenThrow(new BadRequestException("RATE_RULE_NOT_FOUND", "none"));
        var d = guard(false)
                .verify(request("900000", new LoadPricingProvenance("MANUAL", null, null, "Khách mới", date)), "t");
        assertNull(d.quote());
    }

    @Test
    void legacyClientsAreAcceptedButMarkedUnverifiedUnlessRequired() {
        login("DISPATCHER");
        assertEquals(
                LoadPricingGuard.UNVERIFIED,
                guard(false).verify(request("5", null), "t").source());
        assertEquals(
                "LOAD_PRICING_PROVENANCE_REQUIRED",
                assertThrows(BadRequestException.class, () -> guard(true).verify(request("5", null), "t"))
                        .getCode());
    }
}
