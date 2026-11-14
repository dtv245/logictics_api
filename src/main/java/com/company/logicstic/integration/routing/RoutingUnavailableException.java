package com.company.logicstic.integration.routing;

/** Failure raised by a road routing provider. Messages never contain request URLs or credentials. */
public class RoutingUnavailableException extends RuntimeException {

    public enum Reason {
        NOT_CONFIGURED,
        UNAVAILABLE,
        INVALID_RESPONSE,
        REJECTED
    }

    private final Reason reason;

    public RoutingUnavailableException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }

    public String code() {
        return switch (reason) {
            case NOT_CONFIGURED -> "ROUTE_PROVIDER_NOT_CONFIGURED";
            case UNAVAILABLE -> "ROUTE_PROVIDER_UNAVAILABLE";
            case INVALID_RESPONSE -> "ROUTE_PROVIDER_INVALID_RESPONSE";
            case REJECTED -> "ROUTE_PROVIDER_REJECTED";
        };
    }
}
