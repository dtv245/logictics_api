package com.company.logicstic.service.profitability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.company.logicstic.common.BusinessPeriod;
import com.company.logicstic.common.MetricAvailability;
import com.company.logicstic.entity.Invoice;
import com.company.logicstic.entity.InvoiceLineItem;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.ShipmentCost;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.entity.Truck;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.CurrencyMismatchException;
import com.company.logicstic.exception.InvoiceReconciliationException;
import com.company.logicstic.repository.AccessorialChargeRepository;
import com.company.logicstic.repository.InvoiceRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.ProfitabilityReadRepository;
import com.company.logicstic.repository.ProfitabilityReadRepository.TripLoad;
import com.company.logicstic.repository.ShipmentCostRepository;
import com.company.logicstic.repository.TripStopRepository;
import com.company.logicstic.service.calculation.InvoiceReconciliationService;
import com.company.logicstic.service.calculation.TestRoundingPolicies;
import com.company.logicstic.service.cost.AccessorialService;
import com.company.logicstic.service.cost.ShipmentCostEngine;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

class ProfitabilityFactsTest {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    final LoadRepository loads = mock(LoadRepository.class);
    final InvoiceRepository invoices = mock(InvoiceRepository.class);
    final ShipmentCostRepository costs = mock(ShipmentCostRepository.class);
    final AccessorialChargeRepository accessorials = mock(AccessorialChargeRepository.class);
    final TripStopRepository stops = mock(TripStopRepository.class);
    final ProfitabilityReadRepository reports = mock(ProfitabilityReadRepository.class);
    final ProfitabilityService service = new ProfitabilityService(
            loads,
            invoices,
            costs,
            accessorials,
            mock(ShipmentCostEngine.class),
            mock(AccessorialService.class),
            stops,
            TestRoundingPolicies.standard(),
            new InvoiceReconciliationService(TestRoundingPolicies.standard()),
            new ProfitabilityCalculator(new DefaultCostClassificationPolicyV1(), TestRoundingPolicies.standard()),
            new LoadFactsReader(reports, ZONE));

    /** Lets the lane and truck reports find these loads, with the rows the single-load stubs already have. */
    void delivered(LocalDate from, LocalDate to, Load... delivered) {
        boolean every = from == null && to == null;
        BusinessPeriod period = BusinessPeriod.of(from, to, ZONE);
        OffsetDateTime start = period.start(), end = period.end();
        List<Load> all = List.of(delivered);
        List<Invoice> ownInvoices = new ArrayList<>();
        List<ShipmentCost> ownCosts = new ArrayList<>();
        List<TripStop> ownStops = new ArrayList<>();
        Set<TripLoad> onTheirTrips = new HashSet<>();
        for (Load load : all) {
            ownInvoices.addAll(invoices.findAllByLoadId(load.getId()));
            ownCosts.addAll(costs.findByLoadId(load.getId()));
            ownStops.addAll(stops.findByLoadId(load.getId()));
        }
        for (TripStop own : ownStops) {
            for (TripStop stop : stops.findByTripIdOrderByOrderAsc(own.getTrip().getId())) {
                onTheirTrips.add(
                        new TripLoad(stop.getTrip().getId(), stop.getLoad().getId()));
            }
        }
        when(reports.findLoads(every, start, end)).thenReturn(all);
        when(reports.findInvoicesWithLines(every, start, end)).thenReturn(ownInvoices);
        when(reports.findLoadCosts(every, start, end)).thenReturn(ownCosts);
        when(reports.findStopsWithTrip(every, start, end)).thenReturn(ownStops);
        when(reports.findLoadsOnTheirTrips(every, start, end)).thenReturn(List.copyOf(onTheirTrips));
    }

    Load load(String currency) {
        Load load = new Load();
        load.setId(UUID.randomUUID());
        load.setDeliveryCostCurrency(currency);
        load.setDeliveryCostAmount(new BigDecimal("99999"));
        load.setDistance(99999d);
        load.setOriginAddressState("TX");
        load.setDestinationAddressState("CA");
        when(loads.findById(load.getId())).thenReturn(Optional.of(load));
        return load;
    }

    Invoice invoice(Load load, String status, String amount) {
        Invoice invoice = new Invoice();
        invoice.setId(UUID.randomUUID());
        invoice.setLoad(load);
        invoice.setStatus(status);
        invoice.setSubtotalCurrency(load.getDeliveryCostCurrency());
        invoice.setSubtotalAmount(new BigDecimal(amount));
        InvoiceLineItem item = new InvoiceLineItem();
        item.setAmountAmount(new BigDecimal(amount));
        item.setAmountCurrency(load.getDeliveryCostCurrency());
        invoice.setLineItems(List.of(item));
        when(invoices.findAllByLoadId(load.getId())).thenReturn(List.of(invoice));
        return invoice;
    }

    ShipmentCost cost(String basis, String status, String amount, String currency) {
        ShipmentCost cost = new ShipmentCost();
        cost.setCostBasis(basis);
        cost.setStatus(status);
        cost.setAmount(new BigDecimal(amount));
        cost.setCurrency(currency);
        return cost;
    }

    Trip trip(Load load, String actual, String loaded, String empty) {
        Trip trip = new Trip();
        trip.setId(UUID.randomUUID());
        trip.setTotalDistance(999999d);
        trip.setActualDistanceMiles(actual == null ? null : new BigDecimal(actual));
        trip.setLoadedMiles(new BigDecimal(loaded));
        trip.setEmptyMiles(new BigDecimal(empty));
        TripStop stop = new TripStop();
        stop.setTrip(trip);
        stop.setLoad(load);
        when(stops.findByLoadId(load.getId())).thenReturn(List.of(stop));
        when(stops.findByTripIdOrderByOrderAsc(trip.getId())).thenReturn(List.of(stop));
        return trip;
    }

    @Test
    void quoteNeverBecomesActualRevenueAndEmptyCostsHaveZeroProfitButNoPercentage() {
        Load load = load("USD");
        var report = service.byLoad(load.getId(), null);
        assertEquals(new BigDecimal("0.00"), report.actualRevenue());
        assertEquals(new BigDecimal("0.00"), report.allocatedProfit());
        assertEquals(new BigDecimal("0.00"), report.contributionMargin());
        assertNull(report.estimatedCost());
        assertEquals("ZERO_REVENUE_DENOMINATOR", report.marginPercent().reason());
        assertEquals("NO_AUTHORITATIVE_COST_ESTIMATE", report.costVariance().reason());
    }

    @Test
    void excludesEveryNonRevenueInvoiceStatus() {
        Load load = load("USD");
        for (String status : List.of("DRAFT", "CANCELLED", "PENDING_APPROVAL", "APPROVED", "REJECTED")) {
            Invoice invoice = invoice(load, status, "100");
            invoice.setSubtotalCurrency("VND");
            assertEquals(
                    new BigDecimal("0.00"), service.byLoad(load.getId(), null).actualRevenue());
        }
    }

    @Test
    void anUnknownInvoiceStatusStopsTheReportInsteadOfDroppingRevenue() {
        Load load = load("USD");
        invoice(load, "UNKNOWN", "100");
        delivered(null, null, load);

        for (Executable report : List.<Executable>of(
                () -> service.byLoad(load.getId(), null),
                () -> service.getLaneProfitabilityReports(null, null),
                () -> service.getTruckProfitabilityReports(null, null))) {
            assertEquals(
                    "INVOICE_STATUS_UNKNOWN",
                    assertThrows(BadRequestException.class, report).getCode());
        }
    }

    @Test
    void reconcilesEligibleRevenueAndRejectsMixedSourceOrRequestedCurrency() {
        Load load = load("USD");
        Invoice invoice = invoice(load, "ISSUED", "100");
        invoice.getLineItems().getFirst().setAmountAmount(new BigDecimal("99"));
        assertThrows(InvoiceReconciliationException.class, () -> service.byLoad(load.getId(), null));
        invoice.getLineItems().getFirst().setAmountAmount(new BigDecimal("100"));
        assertThrows(CurrencyMismatchException.class, () -> service.byLoad(load.getId(), "VND"));
        invoice.setSubtotalCurrency("VND");
        assertThrows(CurrencyMismatchException.class, () -> service.byLoad(load.getId(), null));
    }

    @Test
    void aLegacyInvoiceWithoutLinesCountsItsSubtotalAndABillingDocumentWithoutLinesIsRejected() {
        Load load = load("VND");
        Invoice invoice = invoice(load, "PAID", "27490000");
        invoice.setLineItems(List.of());
        assertEquals(
                new BigDecimal("27490000"),
                service.byLoad(load.getId(), null)
                        .actualRevenue()
                        .stripTrailingZeros()
                        .setScale(0));
        invoice.setInvoicePurpose("PRIMARY");
        assertThrows(InvoiceReconciliationException.class, () -> service.byLoad(load.getId(), null));
    }

    @Test
    void actualStagesCreditsAndAuthoritativeEstimatesHaveIndependentDimensions() {
        Load load = load("USD");
        invoice(load, "PAID", "100");
        when(costs.findByLoadId(load.getId()))
                .thenReturn(List.of(
                        cost("ACTUAL", "APPROVED", "40", "USD"),
                        cost("ACTUAL", "POSTED", "-10", "USD"),
                        cost("ACTUAL", "VERIFIED", "999", "VND"),
                        cost("ACTUAL", "VOIDED", "999", "VND"),
                        cost("ESTIMATE", "APPROVED", "20", "USD"),
                        cost("ESTIMATE", "VOIDED", "999", "VND"),
                        cost("ESTIMATE", "VERIFIED", "999", "USD"),
                        cost("ACCRUAL", "APPROVED", "999", "USD")));
        var result = service.byLoad(load.getId(), null);
        assertEquals(new BigDecimal("30.00"), result.actualCost());
        assertEquals(new BigDecimal("20.00"), result.estimatedCost());
        assertEquals(new BigDecimal("10.00"), result.costVariance().value());
    }

    @Test
    void explicitMileageProducesUnitEconomicsWithoutLegacyDistance() {
        Load load = load("USD");
        invoice(load, "SENT", "100");
        trip(load, "100", "60", "40");
        when(costs.findByLoadId(load.getId())).thenReturn(List.of(cost("ACTUAL", "POSTED", "20", "USD")));
        var report = service.byLoad(load.getId(), null);
        assertEquals(new BigDecimal("1.0000"), report.revenuePerTotalMile().value());
        assertEquals(new BigDecimal("0.2000"), report.costPerTotalMile().value());
        assertEquals(new BigDecimal("0.3333"), report.breakEvenLoadedRate().value());
    }

    @Test
    void missingTotalMileageCannotPublishBreakEvenFromLoadedSubset() {
        Load load = load("USD");
        trip(load, null, "60", "40");
        assertEquals(
                MetricAvailability.UNAVAILABLE,
                service.byLoad(load.getId(), null).breakEvenLoadedRate().availability());
    }

    @Test
    void sharedTripRejectsAllLoadMileageWithoutGuessingProration() {
        Load load = load("USD");
        Trip trip = trip(load, "100", "60", "40");
        TripStop other = new TripStop();
        other.setLoad(load("USD"));
        other.setTrip(trip);
        var original = stops.findByLoadId(load.getId()).getFirst();
        when(stops.findByTripIdOrderByOrderAsc(trip.getId())).thenReturn(List.of(original, other));
        assertEquals(
                "TRIP_MILEAGE_CANNOT_BE_ATTRIBUTED_ACROSS_MULTIPLE_LOADS",
                service.byLoad(load.getId(), null).breakEvenLoadedRate().reason());
    }

    @Test
    void mileagePartitionMustReconcileBeforeBreakEvenIsAvailable() {
        Load load = load("USD");
        trip(load, "100", "80", "80");
        var report = service.byLoad(load.getId(), null);
        assertEquals(MetricAvailability.AVAILABLE, report.revenuePerTotalMile().availability());
        assertEquals(
                "LOADED_EMPTY_MILES_DO_NOT_RECONCILE",
                report.breakEvenLoadedRate().reason());
    }

    @Test
    void lanesArePartitionedByCurrencyAndNeverAddQuotes() {
        Load usd = load("USD"), vnd = load("VND");
        invoice(usd, "ISSUED", "100");
        invoice(vnd, "ISSUED", "500000");
        delivered(null, null, usd, vnd);
        var reports = service.getLaneProfitabilityReports(null, null);
        assertEquals(2, reports.size());
        assertEquals(
                new BigDecimal("100.00"),
                reports.stream()
                        .filter(r -> r.currency().equals("USD"))
                        .findFirst()
                        .orElseThrow()
                        .totalRevenue());
        assertEquals(
                new BigDecimal("500000"),
                reports.stream()
                        .filter(r -> r.currency().equals("VND"))
                        .findFirst()
                        .orElseThrow()
                        .totalRevenue());
        assertTrue(reports.stream()
                .allMatch(r -> r.totalProfit().compareTo(r.totalRevenue()) == 0
                        && r.averageMarginPercent().compareTo(new BigDecimal("100")) == 0));
    }

    @Test
    void truckReportUsesTripTruckAndRetainsUnattributedBucket() {
        Load load = load("USD"), unknown = load("USD");
        Trip trip = trip(load, "100", "60", "40");
        Truck old = new Truck();
        old.setId(UUID.randomUUID());
        old.setNumber("OLD");
        trip.setTruck(old);
        Truck reassigned = new Truck();
        reassigned.setId(UUID.randomUUID());
        reassigned.setNumber("NEW");
        load.setAssignedTruck(reassigned);
        delivered(null, null, load, unknown);
        var reports = service.getTruckProfitabilityReports(null, null);
        assertEquals(2, reports.size());
        assertTrue(reports.stream().anyMatch(r -> old.getId().equals(r.truckId())));
        var bucket =
                reports.stream().filter(r -> r.truckId() == null).findFirst().orElseThrow();
        assertEquals(1, bucket.loadCount());
        assertEquals(
                MetricAvailability.UNAVAILABLE, bucket.truckAttributionMetric().availability());
    }

    @Test
    void groupedAndAllLoadReportsNeverSilentlyDropCorruptInvoices() {
        Load load = load("USD");
        Invoice invoice = invoice(load, "ISSUED", "100");
        invoice.setSubtotalCurrency("VND");
        delivered(null, null, load);
        when(loads.findAll(any(Pageable.class))).thenReturn(new PageImpl<>(List.of(load)));
        assertThrows(CurrencyMismatchException.class, () -> service.getAllLoadFinancialSummaries(1, 20));
        assertThrows(CurrencyMismatchException.class, () -> service.getLaneProfitabilityReports(null, null));
        assertThrows(CurrencyMismatchException.class, () -> service.getTruckProfitabilityReports(null, null));
    }

    @Test
    void aPeriodReachesTheReportsAsWholeBusinessDays() {
        Load load = load("USD");
        invoice(load, "ISSUED", "100");
        LocalDate first = LocalDate.of(2026, 9, 1), last = LocalDate.of(2026, 9, 30);
        delivered(first, last, load);

        assertEquals(
                new BigDecimal("100.00"),
                service.getLaneProfitabilityReports(first, last).getFirst().totalRevenue());
        assertEquals(
                new BigDecimal("100.00"),
                service.getTruckProfitabilityReports(first, last).getFirst().totalRevenue());
        assertTrue(service.getLaneProfitabilityReports(null, null).isEmpty());
    }
}
