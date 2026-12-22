package com.company.logicstic.domain.rating;

import com.company.logicstic.exception.BadRequestException;
import com.fasterxml.jackson.annotation.JsonCreator;

/** Business-approved V1 linehaul methods; advanced formulas are deliberately absent. */
public enum RatingMethod {
    FLAT,
    PER_MILE;

    @JsonCreator
    public static RatingMethod from(String value) {
        for (var method : values()) {
            if (method.name().equals(value)) {
                return method;
            }
        }
        throw new BadRequestException("UNSUPPORTED_RATE_METHOD", "Rating V1 supports only FLAT and PER_MILE linehaul");
    }
}
