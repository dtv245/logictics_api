package com.company.logicstic.service.load;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.company.logicstic.dto.load.CreateLoadRequest;
import com.company.logicstic.dto.load.UpdateLoadRequest;
import com.company.logicstic.exception.BadRequestException;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.validation.beanvalidation.MethodValidationInterceptor;

class LoadRequestValidatorTest {

    private static final OffsetDateTime PICKUP = OffsetDateTime.parse("2026-11-03T08:00:00Z");
    private static final OffsetDateTime DELIVERY = OffsetDateTime.parse("2026-11-04T08:00:00Z");

    @Test
    @DisplayName("delivery must be strictly after pickup")
    void rejectsDeliveryNotAfterPickup() {
        var equal =
                assertThrows(BadRequestException.class, () -> LoadRequestValidator.validate(request(PICKUP, PICKUP)));
        assertEquals("LOAD_DELIVERY_BEFORE_PICKUP", equal.getCode());

        var earlier = assertThrows(
                BadRequestException.class, () -> LoadRequestValidator.validate(request(PICKUP, PICKUP.minusHours(1))));
        assertEquals("LOAD_DELIVERY_BEFORE_PICKUP", earlier.getCode());
    }

    @Test
    @DisplayName("accepts a delivery after pickup and allows missing dates")
    void acceptsValidOrMissingSchedule() {
        assertDoesNotThrow(() -> LoadRequestValidator.validate(request(PICKUP, DELIVERY)));
        assertDoesNotThrow(() -> LoadRequestValidator.validate(request(PICKUP, null)));
        assertDoesNotThrow(() -> LoadRequestValidator.validate(request(null, DELIVERY)));
    }

    @Test
    @DisplayName(
            "DeliveryAfterPickup constraint rejects delivery on or before pickup for CreateLoadRequest and UpdateLoadRequest")
    void deliveryAfterPickupConstraintRejectsInvalidSchedule() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        CreateLoadRequest equalDates = request(PICKUP, PICKUP);
        var violationsEqual = validator.validate(equalDates);
        assertEquals(1, violationsEqual.size());
        var violation = violationsEqual.iterator().next();
        assertEquals("requestedDeliveryDate", violation.getPropertyPath().toString());
        assertEquals("Requested delivery must be after requested pickup", violation.getMessage());

        CreateLoadRequest earlierDelivery = request(PICKUP, PICKUP.minusHours(1));
        var violationsEarlier = validator.validate(earlierDelivery);
        assertEquals(1, violationsEarlier.size());
        assertEquals(
                "requestedDeliveryDate",
                violationsEarlier.iterator().next().getPropertyPath().toString());

        UpdateLoadRequest updateEqual = asUpdate(equalDates);
        var updateViolations = validator.validate(updateEqual);
        assertEquals(1, updateViolations.size());
        assertEquals(
                "requestedDeliveryDate",
                updateViolations.iterator().next().getPropertyPath().toString());

        assertTrue(validator.validate(request(PICKUP, DELIVERY)).isEmpty());
        assertTrue(validator.validate(request(PICKUP, null)).isEmpty());
        assertTrue(validator.validate(request(null, DELIVERY)).isEmpty());
        assertTrue(validator.validate(request(null, null)).isEmpty());
    }

    @Test
    @DisplayName("DTO annotations reject zero distance, out-of-range coordinates and non-positive cargo")
    void beanValidationRejectsInvalidMeasurements() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        var request = request(PICKUP, DELIVERY);
        assertTrue(validator.validate(request).isEmpty());

        assertEquals(
                1,
                validator
                        .validate(copy(request, 0.0, 41.0, -87.0, 32.0, -96.0, 100.0, 10.0))
                        .size());
        assertEquals(
                1,
                validator
                        .validate(copy(request, 10.0, 91.0, -87.0, 32.0, -96.0, 100.0, 10.0))
                        .size());
        assertEquals(
                1,
                validator
                        .validate(copy(request, 10.0, 41.0, -181.0, 32.0, -96.0, 100.0, 10.0))
                        .size());
        assertEquals(
                1,
                validator
                        .validate(copy(request, 10.0, 41.0, -87.0, 32.0, -96.0, 0.0, 10.0))
                        .size());
        assertEquals(
                1,
                validator
                        .validate(copy(request, 10.0, 41.0, -87.0, 32.0, -96.0, 100.0, -1.0))
                        .size());
    }

    @Test
    @DisplayName("create and update enforce database string and delivery cost precision limits")
    void validatesLoadDatabaseLimitsOnCreateAndUpdate() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        CreateLoadRequest base = request(PICKUP, DELIVERY);
        UpdateLoadRequest update = asUpdate(base);

        assertTrue(validator.validate(base).isEmpty());
        assertTrue(validator.validate(update).isEmpty());
        assertTrue(validator
                .validate(withStorageFields(base, null, null, null, null, new BigDecimal("9999999999999999.99"), "USD"))
                .isEmpty());
        assertTrue(validator
                .validate(asUpdate(
                        withStorageFields(base, null, null, null, null, new BigDecimal("9999999999999999.99"), "USD")))
                .isEmpty());

        assertStorageFieldRejected(validator, base, "notes", "x".repeat(2001));
        assertStorageFieldRejected(validator, base, "unNumber", "x".repeat(17));
        assertStorageFieldRejected(validator, base, "externalSourceId", "x".repeat(101));
        assertStorageFieldRejected(validator, base, "externalBrokerReference", "x".repeat(101));
        assertStorageFieldRejected(validator, base, "deliveryCostCurrency", "USDD");

        assertHasViolation(
                validator,
                withStorageFields(base, null, null, null, null, new BigDecimal("10000000000000000.00"), "USD"),
                "deliveryCostAmount");
        assertHasViolation(
                validator,
                withStorageFields(base, null, null, null, null, new BigDecimal("1.001"), "USD"),
                "deliveryCostAmount");
        assertHasViolation(
                validator,
                asUpdate(
                        withStorageFields(base, null, null, null, null, new BigDecimal("10000000000000000.00"), "USD")),
                "deliveryCostAmount");
        assertHasViolation(
                validator,
                asUpdate(withStorageFields(base, null, null, null, null, new BigDecimal("1.001"), "USD")),
                "deliveryCostAmount");
    }

    @Test
    @DisplayName("service method validation protects create and update when called outside the controller")
    void serviceMethodsValidateRequestDtosBeforeBusinessWork() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();
        LoadService target = new LoadService(null, null, null, null, null, null, null, null, Clock.systemUTC());
        ProxyFactory proxyFactory = new ProxyFactory(target);
        proxyFactory.addAdvice(new MethodValidationInterceptor(validator));
        LoadService service = (LoadService) proxyFactory.getProxy();
        CreateLoadRequest invalid =
                withStorageFields(request(PICKUP, DELIVERY), "x".repeat(2001), null, null, null, BigDecimal.TEN, "USD");

        assertThrows(ConstraintViolationException.class, () -> service.create(invalid));
        assertThrows(ConstraintViolationException.class, () -> service.update(UUID.randomUUID(), asUpdate(invalid)));
    }

    private static void assertStorageFieldRejected(
            Validator validator, CreateLoadRequest base, String field, String value) {
        CreateLoadRequest create = switch (field) {
            case "notes" -> withStorageFields(base, value, null, null, null, base.deliveryCostAmount(), "USD");
            case "unNumber" -> withStorageFields(base, null, value, null, null, base.deliveryCostAmount(), "USD");
            case "externalSourceId" ->
                withStorageFields(base, null, null, value, null, base.deliveryCostAmount(), "USD");
            case "externalBrokerReference" ->
                withStorageFields(base, null, null, null, value, base.deliveryCostAmount(), "USD");
            case "deliveryCostCurrency" ->
                withStorageFields(base, null, null, null, null, base.deliveryCostAmount(), value);
            default -> throw new IllegalArgumentException("Unexpected field " + field);
        };
        assertHasViolation(validator, create, field);
        UpdateLoadRequest update = asUpdate(create);
        assertHasViolation(validator, update, field);
    }

    private static void assertHasViolation(Validator validator, Object request, String field) {
        assertTrue(
                validator.validate(request).stream()
                        .anyMatch(violation ->
                                violation.getPropertyPath().toString().equals(field)),
                () -> "Expected a validation violation for " + field);
    }

    private static CreateLoadRequest withStorageFields(
            CreateLoadRequest r,
            String notes,
            String unNumber,
            String externalSourceId,
            String externalBrokerReference,
            BigDecimal amount,
            String currency) {
        return new CreateLoadRequest(
                r.name(),
                r.type(),
                r.status(),
                r.distance(),
                r.isInProximity(),
                r.customerId(),
                r.assignedTruckId(),
                r.assignedDispatcherId(),
                r.source(),
                r.requestedPickupDate(),
                r.requestedDeliveryDate(),
                notes,
                r.isHazmat(),
                r.hazmatClass(),
                unNumber,
                r.containerId(),
                r.originTerminalId(),
                r.destinationTerminalId(),
                r.externalSourceProvider(),
                externalSourceId,
                externalBrokerReference,
                amount,
                currency,
                r.originAddressLine1(),
                r.originAddressLine2(),
                r.originAddressCity(),
                r.originAddressState(),
                r.originAddressZipCode(),
                r.originAddressCountry(),
                r.originLocationLatitude(),
                r.originLocationLongitude(),
                r.destinationAddressLine1(),
                r.destinationAddressLine2(),
                r.destinationAddressCity(),
                r.destinationAddressState(),
                r.destinationAddressZipCode(),
                r.destinationAddressCountry(),
                r.destinationLocationLatitude(),
                r.destinationLocationLongitude(),
                r.requestedPickupBusinessDate(),
                r.requestedPickupDateProvenance(),
                r.weightLbs(),
                r.volumeCuft());
    }

    private static UpdateLoadRequest asUpdate(CreateLoadRequest r) {
        return new UpdateLoadRequest(
                0L,
                r.name(),
                r.type(),
                r.status(),
                r.distance(),
                r.isInProximity(),
                r.customerId(),
                r.assignedTruckId(),
                r.assignedDispatcherId(),
                r.source(),
                r.requestedPickupDate(),
                r.requestedDeliveryDate(),
                r.notes(),
                r.isHazmat(),
                r.hazmatClass(),
                r.unNumber(),
                r.containerId(),
                r.originTerminalId(),
                r.destinationTerminalId(),
                r.externalSourceProvider(),
                r.externalSourceId(),
                r.externalBrokerReference(),
                r.deliveryCostAmount(),
                r.deliveryCostCurrency(),
                r.originAddressLine1(),
                r.originAddressLine2(),
                r.originAddressCity(),
                r.originAddressState(),
                r.originAddressZipCode(),
                r.originAddressCountry(),
                r.originLocationLatitude(),
                r.originLocationLongitude(),
                r.destinationAddressLine1(),
                r.destinationAddressLine2(),
                r.destinationAddressCity(),
                r.destinationAddressState(),
                r.destinationAddressZipCode(),
                r.destinationAddressCountry(),
                r.destinationLocationLatitude(),
                r.destinationLocationLongitude(),
                r.requestedPickupBusinessDate(),
                r.requestedPickupDateProvenance(),
                r.weightLbs(),
                r.volumeCuft());
    }

    private static CreateLoadRequest request(OffsetDateTime pickup, OffsetDateTime delivery) {
        return new CreateLoadRequest(
                "Load",
                "STANDARD",
                "draft",
                10.0,
                false,
                UUID.randomUUID(),
                null,
                null,
                "MANUAL",
                pickup,
                delivery,
                null,
                false,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                BigDecimal.TEN,
                "USD",
                "1 Main St",
                null,
                "Chicago",
                "IL",
                "60601",
                "US",
                41.0,
                -87.0,
                "2 Oak St",
                null,
                "Dallas",
                "TX",
                "75201",
                "US",
                32.0,
                -96.0,
                null,
                null,
                100.0,
                10.0);
    }

    private static CreateLoadRequest copy(
            CreateLoadRequest r,
            double distance,
            double originLat,
            double originLon,
            double destLat,
            double destLon,
            double weight,
            double volume) {
        return new CreateLoadRequest(
                r.name(),
                r.type(),
                r.status(),
                distance,
                r.isInProximity(),
                r.customerId(),
                r.assignedTruckId(),
                r.assignedDispatcherId(),
                r.source(),
                r.requestedPickupDate(),
                r.requestedDeliveryDate(),
                r.notes(),
                r.isHazmat(),
                r.hazmatClass(),
                r.unNumber(),
                r.containerId(),
                r.originTerminalId(),
                r.destinationTerminalId(),
                r.externalSourceProvider(),
                r.externalSourceId(),
                r.externalBrokerReference(),
                r.deliveryCostAmount(),
                r.deliveryCostCurrency(),
                r.originAddressLine1(),
                r.originAddressLine2(),
                r.originAddressCity(),
                r.originAddressState(),
                r.originAddressZipCode(),
                r.originAddressCountry(),
                originLat,
                originLon,
                r.destinationAddressLine1(),
                r.destinationAddressLine2(),
                r.destinationAddressCity(),
                r.destinationAddressState(),
                r.destinationAddressZipCode(),
                r.destinationAddressCountry(),
                destLat,
                destLon,
                r.requestedPickupBusinessDate(),
                r.requestedPickupDateProvenance(),
                weight,
                volume);
    }
}
