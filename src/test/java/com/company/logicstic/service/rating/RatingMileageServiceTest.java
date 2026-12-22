package com.company.logicstic.service.rating;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.company.logicstic.domain.rating.ContractMileageEvidence;
import com.company.logicstic.domain.rating.IndexBasedFscPolicy;
import com.company.logicstic.domain.rating.RateRule;
import com.company.logicstic.domain.rating.RatingContract;
import com.company.logicstic.domain.rating.RatingMethod;
import com.company.logicstic.domain.rating.RatingMileageBasis;
import com.company.logicstic.domain.rating.RatingMileageComponent;
import com.company.logicstic.domain.rating.RatingPricingDate;
import com.company.logicstic.domain.rating.ResolvedRatingMileage;
import com.company.logicstic.dto.rating.ContractMileageRequest;
import com.company.logicstic.entity.Customer;
import com.company.logicstic.entity.Load;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.CurrencyMismatchException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.LoadRepository;
import com.company.logicstic.repository.RatingMileageRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RatingMileageServiceTest {

    @Mock
    private RatingMileageRepository mileages;

    @Mock
    private LoadRepository loads;

    @Mock
    private EmployeeRepository employees;

    @Mock
    private RatePolicyService policies;

    @Mock
    private LoadRatingContextService dates;

    @Spy
    private Clock clock = Clock.systemUTC();

    @InjectMocks
    private RatingMileageService service;

    private final UUID loadId = UUID.randomUUID();
    private final UUID customerId = UUID.randomUUID();
    private final UUID contractId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();
    private final UUID evidenceId = UUID.randomUUID();
    private final LocalDate pricingDate = LocalDate.of(2026, 1, 1);

    private RateRule rule(RatingMileageBasis basis) {
        return new RateRule(
                UUID.randomUUID(),
                1,
                10,
                customerId,
                contractId,
                1,
                "CHI-DET",
                "DRY_VAN",
                "STANDARD",
                "T1",
                "USD",
                pricingDate,
                null,
                RatingMethod.PER_MILE,
                BigDecimal.ONE,
                basis,
                null,
                null,
                null,
                "RatingPolicyV1",
                1,
                UUID.randomUUID(),
                OffsetDateTime.now());
    }

    private RateRule fscRule(RatingMileageBasis basis) {
        var fscPolicy = new IndexBasedFscPolicy(
                basis, "EIA", "US", 7, new BigDecimal("6.0"), new BigDecimal("2.50"), "USD", "GALLON");
        return new RateRule(
                UUID.randomUUID(),
                1,
                10,
                customerId,
                contractId,
                1,
                "CHI-DET",
                "DRY_VAN",
                "STANDARD",
                "T1",
                "USD",
                pricingDate,
                null,
                RatingMethod.PER_MILE,
                BigDecimal.ONE,
                basis,
                null,
                null,
                fscPolicy,
                "RatingPolicyV1",
                1,
                UUID.randomUUID(),
                OffsetDateTime.now());
    }

    private Load mockLoad() {
        var l = new Load();
        var c = new Customer();
        c.setId(customerId);
        l.setCustomer(c);
        when(loads.findById(loadId)).thenReturn(Optional.of(l));
        when(dates.pricingDate(loadId))
                .thenReturn(new RatingPricingDate(pricingDate, "LOAD_REQUESTED_PICKUP_DATE", UUID.randomUUID()));
        return l;
    }

    private RatingContract mockContract(String currency) {
        var contract = new RatingContract(
                contractId,
                1,
                customerId,
                currency,
                pricingDate.minusDays(10),
                pricingDate.plusDays(10),
                actorId,
                OffsetDateTime.now());
        when(policies.getContract(contractId, 1)).thenReturn(contract);
        return contract;
    }

    private ContractMileageEvidence mockEvidence(RatingMileageComponent component, String currency, BigDecimal miles) {
        var evidence = new ContractMileageEvidence(
                evidenceId,
                loadId,
                component,
                contractId,
                1,
                currency,
                miles,
                "MILE",
                miles,
                "Agreed contract route miles",
                actorId,
                OffsetDateTime.now());
        when(mileages.evidence(evidenceId)).thenReturn(Optional.of(evidence));
        return evidence;
    }

    @Test
    @DisplayName("minimumIsNotApplicableNotZeroMiles: MINIMUM_CHARGE resolves to NOT_APPLICABLE with null miles")
    void minimumIsNotApplicableNotZeroMiles() {
        var r = service.resolve(loadId, RatingMileageComponent.MINIMUM_CHARGE, null, null, rule(null));
        assertEquals("NOT_APPLICABLE", r.mileageBasis());
        assertNull(r.eligibleMiles());
        verifyNoInteractions(mileages, loads, dates);
    }

    @Test
    @DisplayName(
            "plannedAndActualNeverFallbackToOtherOrTripLegacyFields: non-contract miles basis throws RATE_MILEAGE_UNAVAILABLE")
    void plannedAndActualNeverFallbackToOtherOrTripLegacyFields() {
        mockLoad();
        for (var basis : new RatingMileageBasis[] {
            RatingMileageBasis.PLANNED_LOAD_MILES,
            RatingMileageBasis.ACTUAL_LOADED_MILES,
            RatingMileageBasis.ACTUAL_ALL_MILES
        }) {
            assertEquals(
                    "RATE_MILEAGE_UNAVAILABLE",
                    assertThrows(
                                    BadRequestException.class,
                                    () -> service.resolve(
                                            loadId, RatingMileageComponent.LINEHAUL, basis, null, rule(basis)))
                            .getCode());
        }
        verify(mileages, never()).evidence(any());
    }

    @Test
    @DisplayName("multiLoadTripNeedsExplicitAttributionRatherThanAllocation")
    void multiLoadTripNeedsExplicitAttributionRatherThanAllocation() {
        mockLoad();
        when(mileages.hasMultiLoadTrip(loadId)).thenReturn(true);
        assertEquals(
                "RATE_MILEAGE_ATTRIBUTION_REQUIRED",
                assertThrows(
                                BadRequestException.class,
                                () -> service.resolve(
                                        loadId,
                                        RatingMileageComponent.LINEHAUL,
                                        RatingMileageBasis.ACTUAL_ALL_MILES,
                                        null,
                                        rule(RatingMileageBasis.ACTUAL_ALL_MILES)))
                        .getCode());
    }

    @Test
    @DisplayName("componentCannotOverridePolicyBasisAndMissingEvidenceIsNotZero")
    void componentCannotOverridePolicyBasisAndMissingEvidenceIsNotZero() {
        assertEquals(
                "RATING_VALIDATION_REQUIRED",
                assertThrows(
                                BadRequestException.class,
                                () -> service.resolve(
                                        loadId,
                                        RatingMileageComponent.LINEHAUL,
                                        RatingMileageBasis.ACTUAL_ALL_MILES,
                                        null,
                                        rule(RatingMileageBasis.CONTRACT_MILES)))
                        .getCode());
        mockLoad();
        assertEquals(
                "RATE_MILEAGE_UNAVAILABLE",
                assertThrows(
                                BadRequestException.class,
                                () -> service.resolve(
                                        loadId,
                                        RatingMileageComponent.LINEHAUL,
                                        RatingMileageBasis.CONTRACT_MILES,
                                        null,
                                        rule(RatingMileageBasis.CONTRACT_MILES)))
                        .getCode());
    }

    @Test
    @DisplayName("resolve: LINEHAUL CONTRACT_MILES succeeds and returns exact eligible miles")
    void resolveLinehaulContractMilesSuccess() {
        mockLoad();
        mockContract("USD");
        mockEvidence(RatingMileageComponent.LINEHAUL, "USD", new BigDecimal("250.500"));

        ResolvedRatingMileage resolved = service.resolve(
                loadId,
                RatingMileageComponent.LINEHAUL,
                RatingMileageBasis.CONTRACT_MILES,
                evidenceId,
                rule(RatingMileageBasis.CONTRACT_MILES));

        assertThat(resolved).isNotNull();
        assertThat(resolved.componentType()).isEqualTo(RatingMileageComponent.LINEHAUL);
        assertThat(resolved.eligibleMiles()).isEqualByComparingTo("250.500");
        assertThat(resolved.originalUnit()).isEqualTo("MILE");
        assertThat(resolved.evidenceId()).isEqualTo(evidenceId);
    }

    @Test
    @DisplayName("resolve: FSC CONTRACT_MILES succeeds and returns exact eligible miles")
    void resolveFscContractMilesSuccess() {
        mockLoad();
        mockContract("USD");
        mockEvidence(RatingMileageComponent.FSC, "USD", new BigDecimal("500.000"));

        ResolvedRatingMileage resolved = service.resolve(
                loadId,
                RatingMileageComponent.FSC,
                RatingMileageBasis.CONTRACT_MILES,
                evidenceId,
                fscRule(RatingMileageBasis.CONTRACT_MILES));

        assertThat(resolved).isNotNull();
        assertThat(resolved.componentType()).isEqualTo(RatingMileageComponent.FSC);
        assertThat(resolved.eligibleMiles()).isEqualByComparingTo("500.000");
    }

    @Test
    @DisplayName(
            "resolve: throws CurrencyMismatchException when evidence currency differs from rate rule currency (Rule 5)")
    void resolveThrowsCurrencyMismatch() {
        mockLoad();
        mockContract("CAD");
        mockEvidence(RatingMileageComponent.LINEHAUL, "CAD", new BigDecimal("100.000")); // Evidence in CAD, rule in USD

        assertThatThrownBy(() -> service.resolve(
                        loadId,
                        RatingMileageComponent.LINEHAUL,
                        RatingMileageBasis.CONTRACT_MILES,
                        evidenceId,
                        rule(RatingMileageBasis.CONTRACT_MILES)))
                .isInstanceOf(CurrencyMismatchException.class);
    }

    @Test
    @DisplayName("resolve: throws BadRequestException when evidence belongs to a different Load")
    void resolveLoadMismatchThrows() {
        mockLoad();
        UUID otherLoadId = UUID.randomUUID();
        var evidence = new ContractMileageEvidence(
                evidenceId,
                otherLoadId,
                RatingMileageComponent.LINEHAUL,
                contractId,
                1,
                "USD",
                new BigDecimal("100"),
                "MILE",
                new BigDecimal("100"),
                "provenance",
                actorId,
                OffsetDateTime.now());
        when(mileages.evidence(evidenceId)).thenReturn(Optional.of(evidence));

        assertThatThrownBy(() -> service.resolve(
                        loadId,
                        RatingMileageComponent.LINEHAUL,
                        RatingMileageBasis.CONTRACT_MILES,
                        evidenceId,
                        rule(RatingMileageBasis.CONTRACT_MILES)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Mileage evidence belongs to another Load/component");
    }

    @Test
    @DisplayName("resolve: throws BadRequestException when evidence component does not match requested component")
    void resolveComponentMismatchThrows() {
        mockLoad();
        mockEvidence(RatingMileageComponent.FSC, "USD", new BigDecimal("100")); // Evidence is FSC, requested LINEHAUL

        assertThatThrownBy(() -> service.resolve(
                        loadId,
                        RatingMileageComponent.LINEHAUL,
                        RatingMileageBasis.CONTRACT_MILES,
                        evidenceId,
                        rule(RatingMileageBasis.CONTRACT_MILES)))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Mileage evidence belongs to another Load/component");
    }

    @Test
    @DisplayName("resolve: throws BadRequestException when rule customer disagrees with load customer")
    void resolveRuleCustomerMismatchThrows() {
        mockLoad();
        mockContract("USD");
        mockEvidence(RatingMileageComponent.LINEHAUL, "USD", new BigDecimal("100"));

        UUID differentCustomer = UUID.randomUUID();
        var ruleDifferentCustomer = new RateRule(
                UUID.randomUUID(),
                1,
                10,
                differentCustomer,
                contractId,
                1,
                "CHI-DET",
                "DRY_VAN",
                "STANDARD",
                "T1",
                "USD",
                pricingDate,
                null,
                RatingMethod.PER_MILE,
                BigDecimal.ONE,
                RatingMileageBasis.CONTRACT_MILES,
                null,
                null,
                null,
                "RatingPolicyV1",
                1,
                UUID.randomUUID(),
                OffsetDateTime.now());

        assertThatThrownBy(() -> service.resolve(
                        loadId,
                        RatingMileageComponent.LINEHAUL,
                        RatingMileageBasis.CONTRACT_MILES,
                        evidenceId,
                        ruleDifferentCustomer))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Contract mileage disagrees with selected rule customer/contract version");
    }

    @Test
    @DisplayName(
            "resolve: throws BadRequestException when rule contract version disagrees with evidence contract version")
    void resolveRuleContractVersionMismatchThrows() {
        mockLoad();
        mockContract("USD");
        mockEvidence(RatingMileageComponent.LINEHAUL, "USD", new BigDecimal("100")); // evidence has version 1

        var ruleDifferentVersion = new RateRule(
                UUID.randomUUID(),
                1,
                10,
                customerId,
                contractId,
                2,
                "CHI-DET",
                "DRY_VAN",
                "STANDARD",
                "T1",
                "USD",
                pricingDate,
                null,
                RatingMethod.PER_MILE,
                BigDecimal.ONE,
                RatingMileageBasis.CONTRACT_MILES,
                null,
                null,
                null,
                "RatingPolicyV1",
                1,
                UUID.randomUUID(),
                OffsetDateTime.now());

        assertThatThrownBy(() -> service.resolve(
                        loadId,
                        RatingMileageComponent.LINEHAUL,
                        RatingMileageBasis.CONTRACT_MILES,
                        evidenceId,
                        ruleDifferentVersion))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Contract mileage disagrees with selected rule customer/contract version");
    }

    @Test
    @DisplayName("capture: succeeds with valid ContractMileageRequest and persists evidence")
    void captureSuccess() {
        var req = new ContractMileageRequest(
                RatingMileageComponent.LINEHAUL,
                contractId,
                1,
                new BigDecimal("123.450"),
                "MILE",
                "Driver route sheet verification");

        var load = new Load();
        var customer = new Customer();
        customer.setId(customerId);
        load.setCustomer(customer);

        when(employees.existsById(actorId)).thenReturn(true);
        when(loads.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));
        when(dates.pricingDate(loadId))
                .thenReturn(new RatingPricingDate(pricingDate, "LOAD_REQUESTED_PICKUP_DATE", UUID.randomUUID()));
        when(policies.getContract(contractId, 1))
                .thenReturn(new RatingContract(
                        contractId,
                        1,
                        customerId,
                        "USD",
                        pricingDate.minusDays(5),
                        pricingDate.plusDays(5),
                        actorId,
                        OffsetDateTime.now()));

        var savedEvidence = new ContractMileageEvidence(
                evidenceId,
                loadId,
                RatingMileageComponent.LINEHAUL,
                contractId,
                1,
                "USD",
                new BigDecimal("123.450"),
                "MILE",
                new BigDecimal("123.450"),
                "Driver route sheet verification",
                actorId,
                OffsetDateTime.now());
        when(mileages.evidence(any(UUID.class))).thenReturn(Optional.of(savedEvidence));

        ContractMileageEvidence captured = service.capture(loadId, req, actorId);

        assertThat(captured).isNotNull();
        assertThat(captured.normalizedMiles()).isEqualByComparingTo("123.450");
        verify(mileages).capture(any(ContractMileageEvidence.class));
    }

    @Test
    @DisplayName("capture: throws BadRequestException when actor does not exist")
    void captureUnknownActorThrows() {
        var req = new ContractMileageRequest(
                RatingMileageComponent.LINEHAUL, contractId, 1, new BigDecimal("100"), "MILE", "Agreed route");
        when(employees.existsById(actorId)).thenReturn(false);

        assertThatThrownBy(() -> service.capture(loadId, req, actorId))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Persisted authenticated employee actor required");
    }

    @Test
    @DisplayName("capture: throws ResourceNotFoundException when load does not exist")
    void captureLoadNotFoundThrows() {
        var req = new ContractMileageRequest(
                RatingMileageComponent.LINEHAUL, contractId, 1, new BigDecimal("100"), "MILE", "Agreed route");
        when(employees.existsById(actorId)).thenReturn(true);
        when(loads.findByIdForUpdate(loadId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.capture(loadId, req, actorId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Load not found");
    }

    @Test
    @DisplayName("capture: throws BadRequestException when contract customer does not match load customer")
    void captureContractCustomerMismatchThrows() {
        var req = new ContractMileageRequest(
                RatingMileageComponent.LINEHAUL, contractId, 1, new BigDecimal("100"), "MILE", "Agreed route");

        var load = new Load();
        var customer = new Customer();
        customer.setId(customerId);
        load.setCustomer(customer);

        UUID differentCustomer = UUID.randomUUID();
        when(employees.existsById(actorId)).thenReturn(true);
        when(loads.findByIdForUpdate(loadId)).thenReturn(Optional.of(load));
        when(dates.pricingDate(loadId))
                .thenReturn(new RatingPricingDate(pricingDate, "LOAD_REQUESTED_PICKUP_DATE", UUID.randomUUID()));
        when(policies.getContract(contractId, 1))
                .thenReturn(new RatingContract(
                        contractId,
                        1,
                        differentCustomer,
                        "USD",
                        pricingDate.minusDays(5),
                        pricingDate.plusDays(5),
                        actorId,
                        OffsetDateTime.now()));

        assertThatThrownBy(() -> service.capture(loadId, req, actorId))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Contract customer/effective date must agree with Load business date");
    }
}
