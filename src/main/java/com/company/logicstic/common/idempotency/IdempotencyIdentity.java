package com.company.logicstic.common.idempotency;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/** The request scope used for idempotency lookup: authenticated actor, operation, and key. */
public record IdempotencyIdentity(UUID actorId, Operation operation, String key) {
    public IdempotencyIdentity {
        Objects.requireNonNull(actorId, "actorId");
        Objects.requireNonNull(operation, "operation");
        key = IdempotencyKeyValidator.validateRequired(key);
    }

    /** No key means no idempotency identity, preserving the endpoint's existing behavior. */
    public static Optional<IdempotencyIdentity> fromOptionalKey(UUID actorId, Operation operation, String key) {
        return IdempotencyKeyValidator.validateOptional(key)
                .map(validKey -> new IdempotencyIdentity(actorId, operation, validKey));
    }

    @Override
    public String toString() {
        return "IdempotencyIdentity[actorId=<redacted>, operation=" + operation + ", key=<redacted>]";
    }

    public enum Operation {
        LOAD_CREATE("POST /loads"),
        TRIP_CREATE("POST /trips");

        private final String contractValue;

        Operation(String contractValue) {
            this.contractValue = contractValue;
        }

        public String contractValue() {
            return contractValue;
        }
    }
}
