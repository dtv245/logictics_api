package com.company.logicstic.common.idempotency;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.company.logicstic.dto.trip.CreateTripRequest;
import com.company.logicstic.exception.ApiException;
import com.company.logicstic.exception.GlobalExceptionHandler;
import com.company.logicstic.service.rating.RatingFingerprintService;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

class IdempotencySupportTest {
    private final ObjectMapper json = new ObjectMapper();
    private final IdempotencyFingerprintService fingerprints =
            new IdempotencyFingerprintService(json, new RatingFingerprintService(json));

    @Test
    void acceptsKeysAtBothLengthBoundariesAndAllowedCharacters() {
        assertThat(IdempotencyKeyValidator.validateOptional("12345678")).contains("12345678");
        String maximumLengthKey = "A_z-9" + "x".repeat(123);
        assertThat(maximumLengthKey).hasSize(128);
        assertThat(IdempotencyKeyValidator.validateOptional(maximumLengthKey)).contains(maximumLengthKey);
    }

    @Test
    void rejectsKeysThatAreTooShortTooLongOrContainDisallowedCharacters() {
        assertInvalidKey("1234567");
        assertInvalidKey("x".repeat(129));
        assertInvalidKey("abc1234*");
        assertInvalidKey("1234 678");
    }

    @Test
    void invalidKeyUsesTheExistingBadRequestProblemEnvelope() {
        ApiException exception = org.assertj.core.api.Assertions.catchThrowableOfType(
                () -> IdempotencyKeyValidator.validateOptional("bad key"), ApiException.class);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/loads");

        var response = new GlobalExceptionHandler().handleApiException(exception, request);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().code()).isEqualTo(IdempotencyKeyValidator.INVALID_KEY_CODE);
        assertThat(response.getBody().errors()).hasSize(1);
        assertThat(response.getBody().errors().get(0).field()).isEqualTo("Idempotency-Key");
    }

    @Test
    void absentKeyProducesNoIdempotencyIdentity() {
        assertThat(IdempotencyKeyValidator.validateOptional(null)).isEmpty();
        assertThat(IdempotencyIdentity.fromOptionalKey(null, null, null)).isEmpty();
    }

    @Test
    void fingerprintsAreStableAcrossObjectKeyOrderAndBigDecimalScale() {
        Map<String, Object> first = new LinkedHashMap<>();
        first.put("tripName", "Linehaul");
        first.put("rate", new BigDecimal("1.0"));
        first.put("attributes", linkedMap("terminal", "A", "priority", 2));

        Map<String, Object> reordered = new LinkedHashMap<>();
        reordered.put("attributes", linkedMap("priority", 2, "terminal", "A"));
        reordered.put("rate", new BigDecimal("1.00"));
        reordered.put("tripName", "Linehaul");

        assertThat(fingerprints.fingerprint(first)).isEqualTo(fingerprints.fingerprint(reordered));
    }

    @Test
    void fingerprintChangesWhenClientSuppliedDataChanges() {
        assertThat(fingerprints.fingerprint(Map.of("name", "Trip", "distance", new BigDecimal("1.00"))))
                .isNotEqualTo(fingerprints.fingerprint(Map.of("name", "Trip", "distance", new BigDecimal("1.01"))));
    }

    @Test
    void explicitlyExcludedServerGeneratedFieldsDoNotChangeFingerprint() {
        Map<String, Object> withServerFields = Map.of(
                "id", UUID.randomUUID(),
                "createdAt", "2026-11-07T00:00:00Z",
                "name", "Trip");

        assertThat(fingerprints.fingerprint(withServerFields, Set.of("id", "createdAt")))
                .isEqualTo(fingerprints.fingerprint(Map.of("name", "Trip")));
    }

    @Test
    void fingerprintingDoesNotMutateTheRequestTree() {
        ObjectNode request = json.createObjectNode().put("id", "server-id").put("name", "Trip");
        String originalJson = request.toString();

        fingerprints.fingerprint(request, Set.of("id"));

        assertThat(request.toString()).isEqualTo(originalJson);
    }

    @Test
    void identicalTripPayloadsCanHaveSameFingerprintButDifferentKeysRemainDifferentIdentities() {
        CreateTripRequest firstPayload = new CreateTripRequest("Linehaul", 120.0, "PLANNED", null);
        CreateTripRequest samePayload = new CreateTripRequest("Linehaul", 120.0, "PLANNED", null);
        UUID actor = UUID.fromString("415d2158-8a47-41a8-97d1-4dd7d619e001");

        assertThat(fingerprints.fingerprint(firstPayload)).isEqualTo(fingerprints.fingerprint(samePayload));

        IdempotencyIdentity first = new IdempotencyIdentity(actor,
                IdempotencyIdentity.Operation.TRIP_CREATE, "trip-key-0001");
        IdempotencyIdentity retryIntent = new IdempotencyIdentity(actor,
                IdempotencyIdentity.Operation.TRIP_CREATE, "trip-key-0002");
        assertThat(first).isNotEqualTo(retryIntent);
        assertThat(first.operation().contractValue()).isEqualTo("POST /trips");
        assertThat(first.toString()).doesNotContain("trip-key-0001");
        assertThat(first.toString()).doesNotContain(actor.toString());
    }

    private static void assertInvalidKey(String key) {
        assertThatThrownBy(() -> IdempotencyKeyValidator.validateOptional(key))
                .isInstanceOfSatisfying(ApiException.class, exception -> {
                    assertThat(exception.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(exception.getCode()).isEqualTo(IdempotencyKeyValidator.INVALID_KEY_CODE);
                    assertThat(exception.getErrors()).hasSize(1);
                    assertThat(exception.getErrors().get(0).field()).isEqualTo("Idempotency-Key");
                });
    }

    private static Map<String, Object> linkedMap(String firstKey, Object firstValue, String secondKey, Object secondValue) {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put(firstKey, firstValue);
        values.put(secondKey, secondValue);
        return values;
    }
}
