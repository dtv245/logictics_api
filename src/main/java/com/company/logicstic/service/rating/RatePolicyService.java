package com.company.logicstic.service.rating;

import com.company.logicstic.common.CurrencyGuard;
import com.company.logicstic.domain.rating.RateRule;
import com.company.logicstic.domain.rating.RatingContract;
import com.company.logicstic.dto.rating.RateRuleRequest;
import com.company.logicstic.dto.rating.RatingContractRequest;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.ResourceNotFoundException;
import com.company.logicstic.repository.RatePolicyRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class RatePolicyService {
    private final RatePolicyRepository policies;
    private final Clock clock;

    @Transactional
    public RatingContract createContract(RatingContractRequest request, UUID actor) {
        RatePolicyValidator.contract(request);
        actor(actor);
        customer(request.customerId());
        UUID id = UUID.randomUUID();
        var at = OffsetDateTime.now(clock);
        policies.createContractIdentity(id, request.customerId(), actor, at);
        policies.appendContract(contract(id, 1, request, actor, at));
        return getContract(id, 1);
    }

    @Transactional
    public RatingContract newContractVersion(UUID id, int expectedVersion, RatingContractRequest request, UUID actor) {
        RatePolicyValidator.contract(request);
        actor(actor);
        if (!policies.lockContract(id)) {
            throw new ResourceNotFoundException("Rating contract not found");
        }
        requireLatest(expectedVersion, policies.latestContractVersion(id));
        if (!getContract(id, expectedVersion).customerId().equals(request.customerId())) {
            throw new BadRequestException(
                    "INVALID_RATE_POLICY", "Contract customer identity cannot change; create another contract");
        }
        policies.appendContract(contract(id, expectedVersion + 1, request, actor, OffsetDateTime.now(clock)));
        return getContract(id, expectedVersion + 1);
    }

    @Transactional
    public RateRule createRule(RateRuleRequest request, UUID actor) {
        validateRuleContext(request, actor);
        UUID id = UUID.randomUUID();
        var at = OffsetDateTime.now(clock);
        policies.createRuleIdentity(id, actor, at);
        policies.appendRule(rule(id, 1, request, actor, at));
        return getRule(id, 1);
    }

    @Transactional
    public RateRule newRuleVersion(UUID id, int expectedVersion, RateRuleRequest request, UUID actor) {
        validateRuleContext(request, actor);
        if (!policies.lockRule(id)) {
            throw new ResourceNotFoundException("Rate rule not found");
        }
        requireLatest(expectedVersion, policies.latestRuleVersion(id));
        policies.appendRule(rule(id, expectedVersion + 1, request, actor, OffsetDateTime.now(clock)));
        return getRule(id, expectedVersion + 1);
    }

    @Transactional(readOnly = true)
    public RatingContract getContract(UUID id, int version) {
        return policies.contract(id, version)
                .orElseThrow(() -> new ResourceNotFoundException("Rating contract version not found"));
    }

    @Transactional(readOnly = true)
    public RateRule getRule(UUID id, int version) {
        return policies.rule(id, version)
                .orElseThrow(() -> new ResourceNotFoundException("Rate rule version not found"));
    }

    private static RatingContract contract(
            UUID id, int version, RatingContractRequest r, UUID actor, OffsetDateTime at) {
        return new RatingContract(
                id,
                version,
                r.customerId(),
                CurrencyGuard.canonical(r.currency()),
                r.effectiveFrom(),
                r.effectiveTo(),
                actor,
                at);
    }

    private static RateRule rule(UUID id, int version, RateRuleRequest r, UUID actor, OffsetDateTime at) {
        return new RateRule(
                id,
                version,
                r.priority(),
                r.customerId(),
                r.contractId(),
                r.contractVersion(),
                r.lane(),
                r.equipment(),
                r.service(),
                r.tier(),
                CurrencyGuard.canonical(r.currency()),
                r.effectiveFrom(),
                r.effectiveTo(),
                r.method(),
                r.baseRate(),
                r.linehaulMileageBasis(),
                r.minimumCharge(),
                r.maximumCharge(),
                r.fsc(),
                RatingV1Rounding.CODE,
                RatingV1Rounding.VERSION,
                actor,
                at);
    }

    private void validateRuleContext(RateRuleRequest r, UUID actor) {
        RatePolicyValidator.rule(r);
        actor(actor);
        if (r.customerId() != null) {
            customer(r.customerId());
        }
        if (r.contractId() == null) {
            return;
        }
        var c = getContract(r.contractId(), r.contractVersion());
        CurrencyGuard.requireSameCurrency(c.currency(), r.currency());
        if ((r.customerId() != null && !r.customerId().equals(c.customerId()))
                || r.effectiveFrom().isBefore(c.effectiveFrom())
                || (c.effectiveTo() != null
                        && (r.effectiveTo() == null || r.effectiveTo().isAfter(c.effectiveTo())))) {
            throw new BadRequestException(
                    "INVALID_RATE_POLICY", "Rule scope/period disagrees with its contract version");
        }
    }

    private void actor(UUID actor) {
        if (actor == null || !policies.actorExists(actor)) {
            throw new BadRequestException("RATING_ACTOR_REQUIRED", "Persisted authenticated employee actor required");
        }
    }

    private void customer(UUID customer) {
        if (!policies.customerExists(customer)) {
            throw new ResourceNotFoundException("Customer not found");
        }
    }

    private void requireLatest(int expected, int latest) {
        if (expected <= 0 || expected != latest) {
            throw new ApiException(
                    HttpStatus.CONFLICT,
                    "RATE_POLICY_VERSION_STALE",
                    "Append from the current version; history cannot be rewritten");
        }
    }
}
