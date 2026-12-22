package com.company.logicstic.domain.rating;

import java.util.List;
import java.util.UUID;

public record RatingInputs(
        UUID loadId,
        RatingPricingDate pricingDate,
        RateMatchContext matchContext,
        String contextSource,
        RateRule rule,
        ResolvedRatingMileage linehaulMileage,
        ResolvedRatingMileage fscMileage,
        List<RatingAccessorialInput> accessorials) {
    public RatingInputs {
        accessorials = List.copyOf(accessorials);
    }
}
