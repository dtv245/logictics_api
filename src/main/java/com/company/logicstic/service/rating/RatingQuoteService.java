package com.company.logicstic.service.rating;

import com.company.logicstic.common.CurrencyGuard;
import com.company.logicstic.domain.rating.FuelIndexObservation;
import com.company.logicstic.domain.rating.RateMatchContext;
import com.company.logicstic.domain.rating.RateRule;
import com.company.logicstic.domain.rating.RatingInputs;
import com.company.logicstic.domain.rating.RatingMethod;
import com.company.logicstic.domain.rating.RatingMileageComponent;
import com.company.logicstic.domain.rating.RatingPricingDate;
import com.company.logicstic.domain.rating.RatingQuote;
import com.company.logicstic.domain.rating.ResolvedRatingMileage;
import com.company.logicstic.dto.rating.RatingQuoteRequest;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.integration.routing.RoadRoutingProvider;
import com.company.logicstic.integration.routing.RoutingUnavailableException;
import com.company.logicstic.repository.CustomerRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Báo giá tạm tính khi tạo Load: cùng RateRuleResolver và RatingEngine với Rating Preview,
 * chỉ khác nguồn quãng đường (tuyến đường bộ backend tự tính thay vì bằng chứng hợp đồng).
 * Không ghi gì vào DB; giá chính thức vẫn phải đi qua preview/accept trên Load đã lưu.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RatingQuoteService {
    static final String PRICING_DATE_SOURCE = "QUOTE_REQUESTED_PICKUP_DATE";
    static final String MILEAGE_SOURCE = "ROUTE_ESTIMATE";
    static final String CONTEXT_SOURCE = "LOAD_CREATE_QUOTE";
    private static final BigDecimal METERS_PER_MILE = new BigDecimal("1609.344");

    private final CustomerRepository customers;
    private final RateRuleResolver rules;
    private final RoadRoutingProvider routing;
    private final FuelIndexProvider indexes;
    private final RatingEngine engine;
    private final RatingFingerprintService fingerprints;

    public RatingQuote quote(RatingQuoteRequest request, String correlationId) {
        if (!customers.existsById(request.customerId())) {
            throw new BadRequestException("RATING_VALIDATION_REQUIRED", "Customer not found in tenant");
        }
        for (String d : new String[] {request.lane(), request.equipment(), request.service(), request.tier()}) {
            if (d != null && d.isBlank()) {
                throw new BadRequestException(
                        "RATING_VALIDATION_REQUIRED", "Configured context dimensions cannot be blank");
            }
        }
        String currency = CurrencyGuard.canonical(request.currency());
        var context = new RateMatchContext(
                request.customerId(),
                request.contractId(),
                request.contractVersion(),
                request.lane(),
                request.equipment(),
                request.service(),
                request.tier(),
                currency,
                request.pickupDate());
        RateRule rule = rules.resolve(context);

        boolean needsMiles = rule.method() == RatingMethod.PER_MILE || rule.fsc() != null;
        RoadRoutingProvider.RouteLeg leg = needsMiles ? route(request) : null;
        BigDecimal meters = leg == null ? null : BigDecimal.valueOf(leg.distanceMeters());
        BigDecimal miles = meters == null ? null : meters.divide(METERS_PER_MILE, 3, RoundingMode.HALF_UP);
        ResolvedRatingMileage linehaul = rule.method() == RatingMethod.PER_MILE
                ? estimate(RatingMileageComponent.LINEHAUL, String.valueOf(rule.linehaulMileageBasis()), meters, miles)
                : null;
        ResolvedRatingMileage fuel = rule.fsc() != null
                ? estimate(RatingMileageComponent.FSC, String.valueOf(rule.fsc().mileageBasis()), meters, miles)
                : null;

        var inputs = new RatingInputs(
                null,
                new RatingPricingDate(request.pickupDate(), PRICING_DATE_SOURCE, null),
                context,
                CONTEXT_SOURCE,
                rule,
                linehaul,
                fuel,
                List.of());
        var observations = rule.fsc() == null
                ? List.<FuelIndexObservation>of()
                : indexes.observations(rule.fsc().indexRegion(), request.pickupDate());
        var preview = fingerprints.stamp(engine.calculate(inputs, observations, correlationId));
        log.info(
                "rating_quote outcome=SUCCESS correlationId={} ruleId={} ruleVersion={}",
                correlationId,
                rule.ruleId(),
                rule.version());
        var route = leg == null ? null : new RatingQuote.Route(routing.name(), meters, leg.durationSeconds(), miles);
        return new RatingQuote(
                RatingQuote.ESTIMATE,
                rule.ruleId(),
                rule.version(),
                rule.method(),
                rule.baseRate(),
                rule.minimumCharge(),
                rule.maximumCharge(),
                request.pickupDate(),
                route,
                preview.lines(),
                preview.subtotal(),
                preview.currency(),
                preview.currencyScale(),
                preview.taxAvailability(),
                preview.roundingPolicyCode(),
                preview.roundingPolicyVersion(),
                preview.calculatedAt(),
                preview.inputHash(),
                preview.resultHash());
    }

    private RoadRoutingProvider.RouteLeg route(RatingQuoteRequest r) {
        try {
            return routing.route(
                    new RoadRoutingProvider.Coordinate(r.originLatitude(), r.originLongitude()),
                    new RoadRoutingProvider.Coordinate(r.destinationLatitude(), r.destinationLongitude()));
        } catch (RoutingUnavailableException ex) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "QUOTE_ROUTING_UNAVAILABLE",
                    "Road routing is unavailable; distance-based quote cannot be calculated");
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("RATING_VALIDATION_REQUIRED", "Invalid route coordinates");
        }
    }

    private ResolvedRatingMileage estimate(
            RatingMileageComponent component, String basis, BigDecimal meters, BigDecimal miles) {
        // capturedAt để null: cùng đầu vào phải ra cùng inputHash/resultHash để lúc tạo Load backend kiểm lại được.
        return new ResolvedRatingMileage(
                component,
                basis,
                MILEAGE_SOURCE,
                routing.name(),
                null,
                meters,
                "METER",
                miles,
                null,
                "Road route estimate for an unsaved Load quote",
                null,
                null);
    }
}
