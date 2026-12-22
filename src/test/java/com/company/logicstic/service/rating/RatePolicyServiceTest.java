package com.company.logicstic.service.rating;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.company.logicstic.domain.rating.RateRule;
import com.company.logicstic.domain.rating.RatingContract;
import com.company.logicstic.domain.rating.RatingMethod;
import com.company.logicstic.domain.rating.RatingMileageBasis;
import com.company.logicstic.dto.rating.RateRuleRequest;
import com.company.logicstic.dto.rating.RatingContractRequest;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.CurrencyMismatchException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.repository.RatePolicyRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

@ExtendWith(MockitoExtension.class)
class RatePolicyServiceTest {

    @Mock
    private RatePolicyRepository policies;

    @Spy
    private Clock clock = Clock.systemUTC();

    @InjectMocks
    private RatePolicyService ratePolicyService;

    private final UUID actorId = UUID.randomUUID();
    private final UUID customerId = UUID.randomUUID();
    private final UUID contractId = UUID.randomUUID();
    private final UUID ruleId = UUID.randomUUID();
    private final LocalDate effectiveFrom = LocalDate.of(2026, 1, 1);
    private final LocalDate effectiveTo = LocalDate.of(2026, 12, 31);

    private RatingContractRequest contractRequest(String currency, LocalDate from, LocalDate to) {
        return new RatingContractRequest(customerId, currency, from, to);
    }

    private RateRuleRequest ruleRequest(UUID cId, Integer cVer, String currency, LocalDate from, LocalDate to) {
        return new RateRuleRequest(
                10,
                customerId,
                cId,
                cVer,
                "CHI-DET",
                "DRY_VAN",
                "STANDARD",
                "TIER_1",
                currency,
                from,
                to,
                RatingMethod.PER_MILE,
                new BigDecimal("2.500"),
                RatingMileageBasis.CONTRACT_MILES,
                new BigDecimal("100.00"),
                new BigDecimal("5000.00"),
                null);
    }

    @Test
    @DisplayName("createContract: succeeds with valid input, persisting and returning version 1")
    void createContractSuccess() {
        var req = contractRequest("USD", effectiveFrom, effectiveTo);
        var expected = new RatingContract(
                contractId, 1, customerId, "USD", effectiveFrom, effectiveTo, actorId, OffsetDateTime.now());

        when(policies.actorExists(actorId)).thenReturn(true);
        when(policies.customerExists(customerId)).thenReturn(true);
        when(policies.contract(any(UUID.class), eq(1))).thenReturn(Optional.of(expected));

        RatingContract created = ratePolicyService.createContract(req, actorId);

        assertThat(created).isNotNull();
        assertThat(created.contractId()).isEqualTo(contractId);
        assertThat(created.version()).isEqualTo(1);
        assertThat(created.currency()).isEqualTo("USD");
        verify(policies)
                .createContractIdentity(any(UUID.class), eq(customerId), eq(actorId), any(OffsetDateTime.class));
        var appended = ArgumentCaptor.forClass(RatingContract.class);
        verify(policies).appendContract(appended.capture());
        assertThat(appended.getValue())
                .usingRecursiveComparison()
                .ignoringFields("contractId", "createdAt")
                .isEqualTo(expected);
    }

    @Test
    @DisplayName("createContract: throws BadRequestException when actor does not exist")
    void createContractUnknownActorThrows() {
        var req = contractRequest("USD", effectiveFrom, effectiveTo);
        when(policies.actorExists(actorId)).thenReturn(false);

        assertThatThrownBy(() -> ratePolicyService.createContract(req, actorId))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Persisted authenticated employee actor required");
    }

    @Test
    @DisplayName("createContract: throws ResourceNotFoundException when customer does not exist")
    void createContractCustomerNotFoundThrows() {
        var req = contractRequest("USD", effectiveFrom, effectiveTo);
        when(policies.actorExists(actorId)).thenReturn(true);
        when(policies.customerExists(customerId)).thenReturn(false);

        assertThatThrownBy(() -> ratePolicyService.createContract(req, actorId))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Customer not found");
    }

    @Test
    @DisplayName("newContractVersion: succeeds and appends next version")
    void newContractVersionSuccess() {
        var req = contractRequest("USD", effectiveFrom, effectiveTo.plusYears(1));
        var current = new RatingContract(
                contractId, 1, customerId, "USD", effectiveFrom, effectiveTo, actorId, OffsetDateTime.now());
        var v2 = new RatingContract(
                contractId,
                2,
                customerId,
                "USD",
                effectiveFrom,
                effectiveTo.plusYears(1),
                actorId,
                OffsetDateTime.now());

        when(policies.actorExists(actorId)).thenReturn(true);
        when(policies.lockContract(contractId)).thenReturn(true);
        when(policies.latestContractVersion(contractId)).thenReturn(1);
        when(policies.contract(contractId, 1)).thenReturn(Optional.of(current));
        when(policies.contract(contractId, 2)).thenReturn(Optional.of(v2));

        RatingContract updated = ratePolicyService.newContractVersion(contractId, 1, req, actorId);

        assertThat(updated.version()).isEqualTo(2);
        var appended = ArgumentCaptor.forClass(RatingContract.class);
        verify(policies).appendContract(appended.capture());
        assertThat(appended.getValue())
                .usingRecursiveComparison()
                .ignoringFields("createdAt")
                .isEqualTo(v2);
    }

    @Test
    @DisplayName("newContractVersion: throws CONFLICT when expectedVersion is stale")
    void newContractVersionStaleVersionThrows() {
        var req = contractRequest("USD", effectiveFrom, effectiveTo);
        when(policies.actorExists(actorId)).thenReturn(true);
        when(policies.lockContract(contractId)).thenReturn(true);
        when(policies.latestContractVersion(contractId)).thenReturn(2); // latest is 2, expected was 1

        assertThatThrownBy(() -> ratePolicyService.newContractVersion(contractId, 1, req, actorId))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    @DisplayName("newContractVersion: throws BadRequestException when changing customer identity")
    void newContractVersionCustomerChangeForbidden() {
        UUID otherCustomer = UUID.randomUUID();
        var req = new RatingContractRequest(otherCustomer, "USD", effectiveFrom, effectiveTo);
        var current = new RatingContract(
                contractId, 1, customerId, "USD", effectiveFrom, effectiveTo, actorId, OffsetDateTime.now());

        when(policies.actorExists(actorId)).thenReturn(true);
        when(policies.lockContract(contractId)).thenReturn(true);
        when(policies.latestContractVersion(contractId)).thenReturn(1);
        when(policies.contract(contractId, 1)).thenReturn(Optional.of(current));

        assertThatThrownBy(() -> ratePolicyService.newContractVersion(contractId, 1, req, actorId))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Contract customer identity cannot change");
    }

    @Test
    @DisplayName("createRule: succeeds for standalone rule without contract")
    void createStandaloneRuleSuccess() {
        var req = ruleRequest(null, null, "USD", effectiveFrom, effectiveTo);
        var expected = new RateRule(
                ruleId,
                1,
                10,
                customerId,
                null,
                null,
                "CHI-DET",
                "DRY_VAN",
                "STANDARD",
                "TIER_1",
                "USD",
                effectiveFrom,
                effectiveTo,
                RatingMethod.PER_MILE,
                new BigDecimal("2.500"),
                RatingMileageBasis.CONTRACT_MILES,
                new BigDecimal("100.00"),
                new BigDecimal("5000.00"),
                null,
                "RatingPolicyV1",
                1,
                actorId,
                OffsetDateTime.now());

        when(policies.actorExists(actorId)).thenReturn(true);
        when(policies.customerExists(customerId)).thenReturn(true);
        when(policies.rule(any(UUID.class), eq(1))).thenReturn(Optional.of(expected));

        RateRule created = ratePolicyService.createRule(req, actorId);

        assertThat(created).isNotNull();
        assertThat(created.tier()).isEqualTo("TIER_1");
        assertThat(created.lane()).isEqualTo("CHI-DET");
        assertThat(created.equipment()).isEqualTo("DRY_VAN");
        assertThat(created.service()).isEqualTo("STANDARD");
        verify(policies).createRuleIdentity(any(UUID.class), eq(actorId), any(OffsetDateTime.class));
        var appended = ArgumentCaptor.forClass(RateRule.class);
        verify(policies).appendRule(appended.capture());
        assertThat(appended.getValue())
                .usingRecursiveComparison()
                .ignoringFields("ruleId", "createdAt")
                .isEqualTo(expected);
    }

    @Test
    @DisplayName("createRule: throws CurrencyMismatchException when rule currency does not match contract currency")
    void createRuleCurrencyMismatchThrows() {
        var req = ruleRequest(contractId, 1, "CAD", effectiveFrom, effectiveTo);
        var contract = new RatingContract(
                contractId, 1, customerId, "USD", effectiveFrom, effectiveTo, actorId, OffsetDateTime.now());

        when(policies.actorExists(actorId)).thenReturn(true);
        when(policies.customerExists(customerId)).thenReturn(true);
        when(policies.contract(contractId, 1)).thenReturn(Optional.of(contract));

        assertThatThrownBy(() -> ratePolicyService.createRule(req, actorId))
                .isInstanceOf(CurrencyMismatchException.class);
    }

    @Test
    @DisplayName("createRule: throws BadRequestException when rule customer disagrees with contract customer")
    void createRuleCustomerDisagreesWithContractThrows() {
        UUID otherCustomer = UUID.randomUUID();
        var req = ruleRequest(contractId, 1, "USD", effectiveFrom, effectiveTo);
        var contract = new RatingContract(
                contractId, 1, otherCustomer, "USD", effectiveFrom, effectiveTo, actorId, OffsetDateTime.now());

        when(policies.actorExists(actorId)).thenReturn(true);
        when(policies.customerExists(customerId)).thenReturn(true);
        when(policies.contract(contractId, 1)).thenReturn(Optional.of(contract));

        assertThatThrownBy(() -> ratePolicyService.createRule(req, actorId))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Rule scope/period disagrees with its contract version");
    }

    @Test
    @DisplayName("createRule: throws BadRequestException when rule effective dates exceed contract dates")
    void createRuleDateRangeExceedsContractThrows() {
        var req = ruleRequest(contractId, 1, "USD", effectiveFrom.minusDays(1), effectiveTo);
        var contract = new RatingContract(
                contractId, 1, customerId, "USD", effectiveFrom, effectiveTo, actorId, OffsetDateTime.now());

        when(policies.actorExists(actorId)).thenReturn(true);
        when(policies.customerExists(customerId)).thenReturn(true);
        when(policies.contract(contractId, 1)).thenReturn(Optional.of(contract));

        assertThatThrownBy(() -> ratePolicyService.createRule(req, actorId))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Rule scope/period disagrees with its contract version");
    }

    @Test
    @DisplayName("newRuleVersion: succeeds and increments version")
    void newRuleVersionSuccess() {
        var req = ruleRequest(null, null, "USD", effectiveFrom, effectiveTo);
        var v2 = new RateRule(
                ruleId,
                2,
                10,
                customerId,
                null,
                null,
                "CHI-DET",
                "DRY_VAN",
                "STANDARD",
                "TIER_1",
                "USD",
                effectiveFrom,
                effectiveTo,
                RatingMethod.PER_MILE,
                new BigDecimal("2.500"),
                RatingMileageBasis.CONTRACT_MILES,
                new BigDecimal("100.00"),
                new BigDecimal("5000.00"),
                null,
                "RatingPolicyV1",
                1,
                actorId,
                OffsetDateTime.now());

        when(policies.actorExists(actorId)).thenReturn(true);
        when(policies.customerExists(customerId)).thenReturn(true);
        when(policies.lockRule(ruleId)).thenReturn(true);
        when(policies.latestRuleVersion(ruleId)).thenReturn(1);
        when(policies.rule(ruleId, 2)).thenReturn(Optional.of(v2));

        RateRule updated = ratePolicyService.newRuleVersion(ruleId, 1, req, actorId);

        assertThat(updated.version()).isEqualTo(2);
        var appended = ArgumentCaptor.forClass(RateRule.class);
        verify(policies).appendRule(appended.capture());
        assertThat(appended.getValue())
                .usingRecursiveComparison()
                .ignoringFields("createdAt")
                .isEqualTo(v2);
    }

    @Test
    @DisplayName("newRuleVersion: throws CONFLICT when version is stale")
    void newRuleVersionStaleThrows() {
        var req = ruleRequest(null, null, "USD", effectiveFrom, effectiveTo);

        when(policies.actorExists(actorId)).thenReturn(true);
        when(policies.customerExists(customerId)).thenReturn(true);
        when(policies.lockRule(ruleId)).thenReturn(true);
        when(policies.latestRuleVersion(ruleId)).thenReturn(3);

        assertThatThrownBy(() -> ratePolicyService.newRuleVersion(ruleId, 1, req, actorId))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    @DisplayName("getContract: throws ResourceNotFoundException when contract version does not exist")
    void getContractNotFoundThrows() {
        when(policies.contract(contractId, 99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> ratePolicyService.getContract(contractId, 99))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Rating contract version not found");
    }

    @Test
    @DisplayName("getRule: throws ResourceNotFoundException when rule version does not exist")
    void getRuleNotFoundThrows() {
        when(policies.rule(ruleId, 99)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> ratePolicyService.getRule(ruleId, 99))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("Rate rule version not found");
    }
}
