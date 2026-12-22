package com.company.logicstic.common;

import com.company.logicstic.common.enums.InvoiceStatus;
import com.company.logicstic.dto.ApiError;
import com.company.logicstic.exception.ApiException;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.springframework.http.HttpStatus;

/**
 * The single, published vocabulary of the free-text status/type columns that clients
 * choose from. Values are UPPER_SNAKE_CASE everywhere: writes accept any letter case
 * and are stored canonical; unknown values are rejected with
 * {@code 400 ENUM_VALUE_INVALID}. List filters canonicalize known values (any letter
 * case matches) and pass other values through unchanged.
 *
 * <p>Keys are {@code <resource>.<field>} as the frontend form contract names them.
 * {@code GET /api/meta/enums} returns this table.
 */
public final class ApiEnumVocabulary {

    public static final String TRUCKS_STATUS = "trucks.status";
    public static final String TRUCKS_TYPE = "trucks.type";
    public static final String LOADS_STATUS = "loads.status";
    public static final String LOADS_TYPE = "loads.type";
    public static final String LOADS_SOURCE = "loads.source";
    public static final String TRIPS_STATUS = "trips.status";
    public static final String CUSTOMERS_STATUS = "customers.status";
    public static final String EMPLOYEES_STATUS = "employees.status";
    public static final String EMPLOYEES_SALARY_TYPE = "employees.salaryType";
    public static final String INVOICES_STATUS = "invoices.status";
    public static final String INVOICES_TYPE = "invoices.type";
    public static final String INVOICES_TAX_BEHAVIOR = "invoices.taxBehavior";
    public static final String PAYMENTS_STATUS = "payments.status";
    public static final String TERMINALS_TYPE = "terminals.type";
    public static final String LOAD_EXCEPTIONS_TYPE = "loadExceptions.type";

    private static final Map<String, List<String>> VALUES = build();

    private ApiEnumVocabulary() {}

    private static Map<String, List<String>> build() {
        Map<String, List<String>> map = new LinkedHashMap<>();
        map.put(TRUCKS_STATUS, List.of("AVAILABLE", "IN_USE", "MAINTENANCE", "OUT_OF_SERVICE"));
        map.put(TRUCKS_TYPE, List.of("SEMI_TRUCK", "FLATBED", "BOX_TRUCK", "TANKER", "REEFER"));
        map.put(
                LOADS_STATUS,
                List.of(
                        "DRAFT",
                        "OPEN",
                        "PENDING",
                        "ASSIGNED",
                        "DISPATCHED",
                        "PICKED_UP",
                        "IN_TRANSIT",
                        "DELIVERED",
                        "COMPLETED",
                        "CANCELLED"));
        map.put(LOADS_TYPE, List.of("FTL", "LTL", "DRY_VAN", "REEFER", "FLATBED", "STANDARD", "EXPEDITED"));
        map.put(LOADS_SOURCE, List.of("MANUAL", "EDI", "DAT", "TRUCKSTOP", "CUSTOMER_PORTAL", "LOAD_BOARD", "API"));
        map.put(TRIPS_STATUS, List.of("PLANNED", "ACTIVE", "IN_PROGRESS", "COMPLETED", "CANCELLED"));
        map.put(CUSTOMERS_STATUS, List.of("ACTIVE", "INACTIVE"));
        map.put(EMPLOYEES_STATUS, List.of("ACTIVE", "ON_LEAVE", "TERMINATED", "INACTIVE"));
        map.put(EMPLOYEES_SALARY_TYPE, List.of("MONTHLY", "HOURLY", "PER_MILE", "PER_TRIP"));
        map.put(
                INVOICES_STATUS,
                Arrays.stream(InvoiceStatus.values()).map(Enum::name).toList());
        map.put(INVOICES_TYPE, List.of("CUSTOMER", "COMMERCIAL", "ADJUSTMENT", "FREIGHT"));
        map.put(INVOICES_TAX_BEHAVIOR, List.of("EXCLUSIVE", "INCLUSIVE", "EXEMPT"));
        // Server-controlled: published for display, never accepted from clients.
        map.put(PAYMENTS_STATUS, List.of("PENDING", "COMPLETED", "PAID", "SUCCEEDED", "SETTLED", "CANCELLED", "VOID"));
        map.put(TERMINALS_TYPE, List.of("SEA_PORT", "RAIL_TERMINAL", "INLAND_DEPOT", "AIR_CARGO", "BORDER_CROSSING"));
        map.put(
                LOAD_EXCEPTIONS_TYPE,
                List.of(
                        "DELAY",
                        "DAMAGE",
                        "SHORTAGE",
                        "OVERAGE",
                        "REFUSED",
                        "ACCIDENT",
                        "BREAKDOWN",
                        "WEATHER",
                        "DOCUMENTATION",
                        "OTHER"));
        return Collections.unmodifiableMap(map);
    }

    /** Every field and its allowed values, in a stable order. */
    public static Map<String, List<String>> all() {
        return VALUES;
    }

    /** Allowed values of {@code field}; fails fast on an unknown key (a programming error). */
    public static List<String> values(String field) {
        List<String> values = VALUES.get(field);
        if (values == null) {
            throw new IllegalArgumentException("Unknown enum field " + field);
        }
        return values;
    }

    /**
     * Canonical form: trimmed, spaces/hyphens collapsed to {@code _}, upper-case
     * ({@code "in use"} → {@code IN_USE}); {@code null} for null/blank. No validation.
     * Migration V66 applies the same rule to stored rows.
     */
    public static String canonical(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.trim().replaceAll("[\\s-]+", "_").toUpperCase(Locale.ROOT);
    }

    /**
     * Canonical value of a required client-supplied field.
     *
     * @throws ApiException {@code 400 ENUM_VALUE_INVALID} when blank or not allowed
     */
    public static String require(String field, String value) {
        String canonical = canonical(value);
        if (canonical == null || !values(field).contains(canonical)) {
            throw invalid(field, value);
        }
        return canonical;
    }

    /** Like {@link #require} but returns {@code fallback} for null/blank input. */
    public static String requireOrDefault(String field, String value, String fallback) {
        return canonical(value) == null ? require(field, fallback) : require(field, value);
    }

    /**
     * List filter value: {@code null} when absent, the canonical value when it is in the
     * vocabulary, otherwise the trimmed input unchanged. Never rejected: a filter only
     * narrows a read, and rows may hold values outside the vocabulary.
     */
    public static String filter(String field, String value) {
        String canonical = canonical(value);
        if (canonical == null) {
            return null;
        }
        return values(field).contains(canonical) ? canonical : value.trim();
    }

    private static ApiException invalid(String field, String value) {
        List<String> allowed = values(field);
        String fieldName = field.substring(field.indexOf('.') + 1);
        return new ApiException(
                HttpStatus.BAD_REQUEST,
                "ENUM_VALUE_INVALID",
                fieldName + " must be one of " + allowed,
                List.of(new ApiError(
                        fieldName,
                        "ENUM_VALUE_INVALID",
                        "must be one of " + String.join(", ", allowed),
                        Map.of("allowed", allowed))),
                Map.of("field", fieldName, "allowed", allowed));
    }
}
