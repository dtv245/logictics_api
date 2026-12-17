package com.company.logicstic.service.payroll;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Which settlement commands a settlement accepts in each status. {@link DriverPayEngine}
 * guards its commands with these sets and every settlement view publishes the result as
 * {@code allowedActions}, so clients never keep their own copy of the state machine.
 *
 * <p>Action names are part of the API contract:
 * <ul>
 *   <li>{@code submitReview}: CALCULATED → IN_REVIEW</li>
 *   <li>{@code approve}: IN_REVIEW → APPROVED</li>
 *   <li>{@code lock}: APPROVED → LOCKED</li>
 *   <li>{@code resolveValidation}: VALIDATION_REQUIRED → CALCULATED</li>
 *   <li>{@code requireValidation}: any open status → VALIDATION_REQUIRED</li>
 *   <li>{@code adjustments}, {@code reversal}: child corrections of a finalized settlement</li>
 * </ul>
 */
public final class SettlementActions {

    public static final String SUBMIT_REVIEW = "submitReview";
    public static final String APPROVE = "approve";
    public static final String LOCK = "lock";
    public static final String RESOLVE_VALIDATION = "resolveValidation";
    public static final String REQUIRE_VALIDATION = "requireValidation";
    public static final String ADJUSTMENTS = "adjustments";
    public static final String REVERSAL = "reversal";

    /** Statuses that can still be reviewed, and therefore sent back for validation. */
    public static final Set<String> OPEN_STATUSES = Set.of("CALCULATED", "VALIDATION_REQUIRED", "IN_REVIEW", "APPROVED");

    /** Statuses whose history is final; corrections are made through child settlements. */
    public static final Set<String> FINALIZED_STATUSES = Set.of("LOCKED", "PAYMENT_SCHEDULED", "PAID");

    private static final Map<String, Set<String>> SOURCE_STATUSES = sourceStatuses();

    private SettlementActions() {
    }

    private static Map<String, Set<String>> sourceStatuses() {
        Map<String, Set<String>> map = new LinkedHashMap<>();
        map.put(SUBMIT_REVIEW, Set.of("CALCULATED"));
        map.put(APPROVE, Set.of("IN_REVIEW"));
        map.put(LOCK, Set.of("APPROVED"));
        map.put(RESOLVE_VALIDATION, Set.of("VALIDATION_REQUIRED"));
        map.put(REQUIRE_VALIDATION, OPEN_STATUSES);
        map.put(ADJUSTMENTS, FINALIZED_STATUSES);
        map.put(REVERSAL, FINALIZED_STATUSES);
        return java.util.Collections.unmodifiableMap(map);
    }

    /** Source statuses per action, in a stable order. */
    public static Map<String, Set<String>> sourceStatusesByAction() {
        return SOURCE_STATUSES;
    }

    /** Actions the settlement accepts in {@code status}, in a stable order; empty when none. */
    public static List<String> allowedFor(String status) {
        if (status == null) return List.of();
        return SOURCE_STATUSES.entrySet().stream()
                .filter(entry -> entry.getValue().contains(status))
                .map(Map.Entry::getKey)
                .toList();
    }
}
