package com.company.logicstic.exception;

import org.springframework.http.HttpStatus;

/**
 * Thrown when an AI dispatch suggestion fails revalidation during approval
 * (e.g. load already assigned, truck maintenance, driver HOS/schedule conflict, or TTL expired).
 * Maps to HTTP 409 Conflict.
 */
public class FeasibilityFailedException extends ApiException {

    public FeasibilityFailedException(String message) {
        super(HttpStatus.CONFLICT, "FEASIBILITY_FAILED", message);
    }
}
