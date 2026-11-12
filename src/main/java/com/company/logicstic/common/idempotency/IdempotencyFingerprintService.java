package com.company.logicstic.common.idempotency;

import com.company.logicstic.service.rating.RatingFingerprintService;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/** Builds a stable SHA-256 fingerprint from request data, excluding explicitly identified server fields. */
@Component
public final class IdempotencyFingerprintService {
    private final ObjectMapper json;
    private final RatingFingerprintService canonicalFingerprints;

    public IdempotencyFingerprintService(ObjectMapper json, RatingFingerprintService canonicalFingerprints) {
        this.json = Objects.requireNonNull(json, "json");
        this.canonicalFingerprints = Objects.requireNonNull(canonicalFingerprints, "canonicalFingerprints");
    }

    /** Request DTOs contain client-supplied fields only, so no fields are excluded by default. */
    public String fingerprint(Object request) {
        return fingerprint(request, Set.of());
    }

    /**
     * Fingerprints only request intent; callers pass exact server-generated JSON property names
     * to exclude when their input representation contains such fields.
     */
    public String fingerprint(Object request, Set<String> serverGeneratedFields) {
        Objects.requireNonNull(request, "request");
        Set<String> excluded = Set.copyOf(Objects.requireNonNull(serverGeneratedFields, "serverGeneratedFields"));
        JsonNode requestTree = json.valueToTree(request).deepCopy();
        removeServerGeneratedFields(requestTree, excluded);
        return canonicalFingerprints.hash(requestTree);
    }

    private void removeServerGeneratedFields(JsonNode node, Set<String> excluded) {
        if (node instanceof ObjectNode object) {
            excluded.forEach(object::remove);
            object.properties().forEach(property -> removeServerGeneratedFields(property.getValue(), excluded));
        } else if (node.isArray()) {
            node.forEach(child -> removeServerGeneratedFields(child, excluded));
        }
    }
}
