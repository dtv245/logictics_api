package com.company.logicstic.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.company.logicstic.exception.ApiException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ApiEnumVocabularyTest {

    @Test
    void publishesTheFifteenContractFieldsInUpperSnakeCase() {
        assertEquals(
                List.of(
                        "trucks.status",
                        "trucks.type",
                        "loads.status",
                        "loads.type",
                        "loads.source",
                        "trips.status",
                        "customers.status",
                        "employees.status",
                        "employees.salaryType",
                        "invoices.status",
                        "invoices.type",
                        "invoices.taxBehavior",
                        "payments.status",
                        "terminals.type",
                        "loadExceptions.type"),
                List.copyOf(ApiEnumVocabulary.all().keySet()));
        ApiEnumVocabulary.all().forEach((field, values) -> {
            assertTrue(!values.isEmpty(), field);
            values.forEach(v -> assertTrue(v.matches("[A-Z][A-Z0-9_]*"), field + "=" + v));
        });
    }

    @Test
    void writesAcceptAnyCaseAndStoreTheCanonicalValue() {
        assertEquals("IN_USE", ApiEnumVocabulary.require(ApiEnumVocabulary.TRUCKS_STATUS, "in_use"));
        assertEquals("IN_USE", ApiEnumVocabulary.require(ApiEnumVocabulary.TRUCKS_STATUS, " In Use "));
        assertEquals("OUT_OF_SERVICE", ApiEnumVocabulary.require(ApiEnumVocabulary.TRUCKS_STATUS, "out-of-service"));
        assertEquals(
                "EXCLUSIVE",
                ApiEnumVocabulary.requireOrDefault(ApiEnumVocabulary.INVOICES_TAX_BEHAVIOR, null, "EXCLUSIVE"));
    }

    @Test
    void unknownOrBlankValuesAreRejectedWithTheAllowedList() {
        var error = assertThrows(
                ApiException.class, () -> ApiEnumVocabulary.require(ApiEnumVocabulary.TRUCKS_STATUS, "parked"));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatus());
        assertEquals("ENUM_VALUE_INVALID", error.getCode());
        assertEquals("status", error.getErrors().getFirst().field());
        assertEquals(
                ApiEnumVocabulary.values(ApiEnumVocabulary.TRUCKS_STATUS),
                error.getParams().get("allowed"));
        assertThrows(ApiException.class, () -> ApiEnumVocabulary.require(ApiEnumVocabulary.TRUCKS_STATUS, " "));
    }

    @Test
    void filtersAreOptionalAndOnlyCanonicalized() {
        assertNull(ApiEnumVocabulary.filter(ApiEnumVocabulary.LOADS_STATUS, null));
        assertNull(ApiEnumVocabulary.filter(ApiEnumVocabulary.LOADS_STATUS, ""));
        assertEquals("IN_TRANSIT", ApiEnumVocabulary.filter(ApiEnumVocabulary.LOADS_STATUS, "in_transit"));
        assertEquals("lost", ApiEnumVocabulary.filter(ApiEnumVocabulary.LOADS_STATUS, " lost "));
        assertThrows(IllegalArgumentException.class, () -> ApiEnumVocabulary.filter("loads.colour", "red"));
    }
}
