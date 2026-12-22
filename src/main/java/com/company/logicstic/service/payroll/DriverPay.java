package com.company.logicstic.service.payroll;

import com.company.logicstic.common.CurrencyGuard;
import com.company.logicstic.entity.DriverPayPolicy;
import com.company.logicstic.entity.PayPeriod;
import com.company.logicstic.entity.SettlementLine;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * The pay of one driver for one period while {@link DriverPayLineCalculator} works it
 * out: the lines, and the inputs that the calculation snapshot keeps as evidence.
 */
final class DriverPay {
    final UUID driverId;
    final PayPeriod period;
    final DriverPayPolicy headerPolicy;
    final String currency;

    final List<SettlementLine> lines = new ArrayList<>();
    final List<MileagePayCalculator.Result> mileage = new ArrayList<>();
    final List<WorkPayCalculator.Result> work = new ArrayList<>();
    final List<PercentagePayCalculator.Result> percentage = new ArrayList<>();
    final List<AccessorialDriverPayCalculator.Result> accessorial = new ArrayList<>();

    private final Map<String, Integer> sourceCounts;
    private final Map<UUID, DriverPayPolicy> policies = new LinkedHashMap<>();
    private final Set<List<Object>> paid = new HashSet<>();

    DriverPay(UUID driverId, PayPeriod period, DriverPayPolicy headerPolicy, Map<String, Integer> sourceCounts) {
        this.driverId = driverId;
        this.period = period;
        this.headerPolicy = headerPolicy;
        this.sourceCounts = sourceCounts;
        this.currency = CurrencyGuard.canonical(headerPolicy.getCurrency());
        policies.put(headerPolicy.getId(), headerPolicy);
    }

    boolean covers(LocalDate day) {
        return day != null && !day.isBefore(period.getStartDate()) && !day.isAfter(period.getEndDate());
    }

    void use(DriverPayPolicy policy) {
        policies.put(policy.getId(), policy);
        CurrencyGuard.requireSameCurrency(currency, policy.getCurrency());
    }

    /** A load, a day or a charge is paid once, however many trips and time entries refer to it. */
    boolean firstTime(Object... key) {
        return paid.add(List.of(key));
    }

    void add(SettlementLine line, LocalDate businessDate) {
        line.setBusinessDate(businessDate);
        lines.add(line);
    }

    BigDecimal mileagePay() {
        return total("MILEAGE");
    }

    BigDecimal loadPay() {
        return total("LOAD", "FLAT_RATE");
    }

    BigDecimal percentagePay() {
        return total("REVENUE_PERCENT");
    }

    BigDecimal hourlyPay() {
        return total("HOURLY", "DAILY");
    }

    BigDecimal accessorialPay() {
        return total("ACCESSORIAL");
    }

    private BigDecimal total(String... lineTypes) {
        List<String> wanted = List.of(lineTypes);
        return lines.stream()
                .filter(line -> wanted.contains(line.getLineType()))
                .map(SettlementLine::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    BigDecimal eligibleMiles() {
        return mileage.stream()
                .map(MileagePayCalculator.Result::eligibleMiles)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    BigDecimal eligibleHours() {
        return work.stream()
                .filter(result -> "HOURLY".equals(result.method()))
                .map(WorkPayCalculator.Result::eligibleQuantity)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    Map<String, Object> snapshotInput(String roundingPolicyVersion) {
        Map<String, Object> input = new LinkedHashMap<>();
        input.put("driverId", driverId);
        input.put("payPeriodId", period.getId());
        input.putAll(sourceCounts);
        input.put("roundingPolicyVersion", roundingPolicyVersion);
        input.put(
                "policies", policies.values().stream().map(DriverPay::evidence).toList());
        input.put("mileageCalculations", mileage);
        input.put("workCalculations", work);
        input.put("percentageCalculations", percentage);
        input.put("accessorialCalculations", accessorial);
        input.put("lines", lines.stream().map(DriverPay::evidence).toList());
        return input;
    }

    Map<String, Object> snapshotResult(BigDecimal grossEarnings, BigDecimal settlementNet) {
        return Map.ofEntries(
                Map.entry("grossEarnings", grossEarnings),
                Map.entry("deductions", total("DEDUCTION")),
                Map.entry("reimbursements", total("REIMBURSEMENT")),
                Map.entry("settlementNet", settlementNet),
                Map.entry("lineCount", lines.size()),
                Map.entry("mileagePay", mileagePay()),
                Map.entry("loadPay", loadPay()),
                Map.entry("percentagePay", percentagePay()),
                Map.entry("hourlyPay", hourlyPay()),
                Map.entry("accessorialPay", accessorialPay()));
    }

    private static Map<String, Object> evidence(DriverPayPolicy policy) {
        return Map.ofEntries(
                Map.entry("id", policy.getId()),
                Map.entry("version", policy.getPolicyVersion()),
                Map.entry("effectiveFrom", policy.getEffectiveFrom()),
                Map.entry("effectiveTo", Objects.toString(policy.getEffectiveTo(), "")),
                Map.entry("method", policy.getPayMethod()));
    }

    private static Map<String, Object> evidence(SettlementLine line) {
        return Map.ofEntries(
                Map.entry("type", line.getLineType()),
                Map.entry("class", line.getLineClass()),
                Map.entry("amount", line.getAmount()),
                Map.entry("currency", line.getCurrency()),
                Map.entry("sourceType", Objects.toString(line.getSourceType(), "")),
                Map.entry("sourceId", Objects.toString(line.getSourceId(), "")),
                Map.entry(
                        "loadId",
                        line.getLoad() == null ? "" : line.getLoad().getId().toString()),
                Map.entry(
                        "tripId",
                        line.getTrip() == null ? "" : line.getTrip().getId().toString()),
                Map.entry("businessDate", Objects.toString(line.getBusinessDate(), "")));
    }
}
