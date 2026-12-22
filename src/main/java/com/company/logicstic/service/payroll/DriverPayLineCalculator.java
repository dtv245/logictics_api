package com.company.logicstic.service.payroll;

import com.company.logicstic.common.CurrencyGuard;
import com.company.logicstic.entity.AccessorialCharge;
import com.company.logicstic.entity.DriverPayPolicy;
import com.company.logicstic.entity.Expense;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.PayPeriod;
import com.company.logicstic.entity.SettlementLine;
import com.company.logicstic.entity.TimeEntry;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.TripDriverAssignment;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.repository.AccessorialChargeRepository;
import com.company.logicstic.repository.ExpenseRepository;
import com.company.logicstic.repository.InvoiceRepository;
import com.company.logicstic.repository.TimeEntryRepository;
import com.company.logicstic.repository.TripDriverAssignmentRepository;
import com.company.logicstic.repository.TripRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Works out the pay lines of one driver for one period from finished trips, time
 * entries, accessorial charges and approved expenses. It saves nothing.
 */
@Component
@RequiredArgsConstructor
public class DriverPayLineCalculator {
    private static final Set<String> DEDUCTION_KINDS = Set.of("DEDUCTION", "ADVANCE", "PENALTY");

    private final DriverPayPolicyResolver policyResolver;
    private final MileagePayCalculator mileageCalculator;
    private final WorkPayCalculator workCalculator;
    private final PercentagePayCalculator percentageCalculator;
    private final AccessorialDriverPayCalculator accessorialCalculator;
    private final SettlementLineFactory lineFactory;
    private final TripDriverAssignmentRepository assignmentRepository;
    private final TimeEntryRepository timeEntryRepository;
    private final AccessorialChargeRepository accessorialRepository;
    private final ExpenseRepository expenseRepository;
    private final InvoiceRepository invoiceRepository;
    private final TripRepository tripRepository;

    /** A trip the driver finished on a day of the period. */
    private record FinishedTrip(TripDriverAssignment assignment, List<Load> loads, LocalDate day) {
        Trip trip() {
            return assignment.getTrip();
        }
    }

    DriverPay calculate(UUID driverId, PayPeriod period) {
        OffsetDateTime from = period.getStartDate().atStartOfDay().atOffset(ZoneOffset.UTC);
        OffsetDateTime to = period.getEndDate().plusDays(1).atStartOfDay().atOffset(ZoneOffset.UTC);
        List<TripDriverAssignment> assignments =
                assignmentRepository.findAssignmentsForDriverPeriod(driverId, from, to);
        List<TimeEntry> timeEntries =
                timeEntryRepository.findByEmployeeIdAndDateGreaterThanEqualAndDateLessThan(driverId, from, to);
        List<Expense> expenses = expenseRepository.findApprovedByEmployeeAndPeriod(driverId, from, to);
        Map<String, Integer> sourceCounts = new LinkedHashMap<>();
        sourceCounts.put("assignments", assignments.size());
        sourceCounts.put("timeEntries", timeEntries.size());
        sourceCounts.put("approvedExpenses", expenses.size());

        DriverPay pay =
                new DriverPay(driverId, period, headerPolicy(driverId, period, assignments, timeEntries), sourceCounts);
        assignments.forEach(assignment -> addTrip(pay, assignment));
        if ("FLAT_RATE".equals(pay.headerPolicy.getPayMethod())) {
            addFlatRate(pay);
        }
        timeEntries.forEach(entry -> addTimeEntry(pay, entry));
        expenses.forEach(expense -> addExpense(pay, expense));
        return pay;
    }

    /** The policy at the period start, or else the first one in force on a day the driver worked. */
    private DriverPayPolicy headerPolicy(
            UUID driverId, PayPeriod period, List<TripDriverAssignment> assignments, List<TimeEntry> entries) {
        LocalDate from = period.getStartDate();
        Optional<DriverPayPolicy> policy = policyResolver.find(driverId, from);
        for (int i = 0; policy.isEmpty() && i < assignments.size(); i++) {
            LocalDate day = finishedOn(assignments.get(i));
            if (day == null || day.isBefore(from) || day.isAfter(period.getEndDate())) {
                continue;
            }
            policy = policyResolver.find(driverId, day);
        }
        for (int i = 0; policy.isEmpty() && i < entries.size(); i++) {
            if (entries.get(i).getDate() == null) {
                continue;
            }
            policy = policyResolver.find(driverId, utcDate(entries.get(i).getDate()));
        }
        return policy.orElseGet(() -> policyResolver.resolve(driverId, from));
    }

    private DriverPayPolicy policyOn(DriverPay pay, LocalDate day) {
        DriverPayPolicy policy = policyResolver.resolve(pay.driverId, day);
        pay.use(policy);
        return policy;
    }

    private void addTrip(DriverPay pay, TripDriverAssignment assignment) {
        LocalDate day = finishedOn(assignment);
        List<Load> loads = loadsOf(assignment.getTrip());
        if (pay.covers(day)) {
            FinishedTrip work = new FinishedTrip(assignment, loads, day);
            DriverPayPolicy policy = policyOn(pay, day);
            switch (policy.getPayMethod()) {
                case "PER_MILE" -> addMileagePay(pay, policy, work);
                case "PER_LOAD" -> addLoadPay(pay, policy, work);
                case "PERCENT_REVENUE" -> addRevenueShare(pay, policy, work);
                default -> {
                    // A flat rate is paid once per period; hourly and daily pay follow the time entries.
                }
            }
        }
        addAccessorials(pay, assignment.getTrip(), loads);
    }

    private void addMileagePay(DriverPay pay, DriverPayPolicy policy, FinishedTrip work) {
        var calculation = mileageCalculator.calculate(work.assignment(), policy);
        pay.mileage.add(calculation);
        pay.add(
                lineFactory.line(
                        "MILEAGE",
                        "EARNING",
                        work.trip(),
                        work.loads().size() == 1 ? work.loads().getFirst() : null,
                        "Mileage pay",
                        calculation.eligibleMiles(),
                        "MILE",
                        policy.getPerMileRate(),
                        calculation.amount(),
                        pay.currency,
                        "TRIP_ASSIGNMENT",
                        work.assignment().getId()),
                work.day());
    }

    private void addLoadPay(DriverPay pay, DriverPayPolicy policy, FinishedTrip work) {
        if (work.loads().isEmpty()) {
            throw new BadRequestException("Trip has no load attribution for per-load pay: "
                    + work.trip().getId());
        }
        for (Load load : work.loads()) {
            if (!pay.firstTime("LOAD", load.getId())) {
                continue;
            }
            var calculation = workCalculator.perLoad(load.getId(), policy);
            pay.work.add(calculation);
            pay.add(
                    lineFactory.line(
                            "LOAD",
                            "EARNING",
                            work.trip(),
                            load,
                            "Per-load pay",
                            BigDecimal.ONE,
                            "LOAD",
                            calculation.amount(),
                            calculation.amount(),
                            pay.currency,
                            "TRIP_ASSIGNMENT",
                            work.assignment().getId()),
                    work.day());
        }
    }

    private void addRevenueShare(DriverPay pay, DriverPayPolicy policy, FinishedTrip work) {
        if (work.loads().isEmpty()) {
            throw new BadRequestException(
                    "REVENUE_PAY_VALIDATION_REQUIRED", "Trip has no attributable eligible load revenue");
        }
        for (Load load : work.loads()) {
            if (!pay.firstTime("REVENUE", load.getId())) {
                continue;
            }
            var calculation =
                    percentageCalculator.calculateBillingChain(invoiceRepository.findAllByLoadId(load.getId()), policy);
            pay.percentage.add(calculation);
            pay.add(
                    lineFactory.line(
                            "REVENUE_PERCENT",
                            "EARNING",
                            work.trip(),
                            load,
                            "Percentage of eligible economic revenue",
                            calculation.eligibleRevenue(),
                            pay.currency,
                            policy.getRevenuePercentage(),
                            calculation.amount(),
                            pay.currency,
                            "INVOICE",
                            calculation.invoiceId()),
                    work.day());
        }
    }

    private void addAccessorials(DriverPay pay, Trip trip, List<Load> loads) {
        List<AccessorialCharge> charges = new ArrayList<>(accessorialRepository.findByTripId(trip.getId()));
        for (Load load : loads) {
            charges.addAll(accessorialRepository.findByLoadId(load.getId()).stream()
                    .filter(charge -> charge.getTrip() == null)
                    .toList());
        }
        for (AccessorialCharge charge : charges) {
            if (!pay.firstTime("ACCESSORIAL", charge.getId())) {
                continue;
            }
            accessorialCalculator
                    .calculate(charge, pay.driverId, pay.period.getStartDate(), pay.period.getEndDate(), pay.currency)
                    .ifPresent(calculation -> addAccessorial(pay, charge, calculation));
        }
    }

    private void addAccessorial(
            DriverPay pay, AccessorialCharge charge, AccessorialDriverPayCalculator.Result calculation) {
        pay.accessorial.add(calculation);
        Trip attributedTrip = calculation.tripId() == null
                ? null
                : tripRepository
                        .findById(calculation.tripId())
                        .orElseThrow(() -> new BadRequestException("Accessorial trip missing"));
        SettlementLine line = lineFactory.line(
                "ACCESSORIAL",
                "EARNING",
                attributedTrip,
                charge.getLoad(),
                "Approved driver accessorial",
                BigDecimal.ONE,
                "CHARGE",
                calculation.amount(),
                calculation.amount(),
                pay.currency,
                "ACCESSORIAL",
                charge.getId());
        line.setAccessorialCharge(charge);
        pay.add(line, utcDate(charge.getOccurredAt()));
    }

    private void addFlatRate(DriverPay pay) {
        LocalDate from = pay.period.getStartDate();
        if (pay.headerPolicy.getEffectiveFrom().isAfter(from)) {
            throw new BadRequestException(
                    "FLAT_PAY_VALIDATION_REQUIRED", "Flat period policy must be effective at period start");
        }
        var calculation = workCalculator.flat(pay.period.getId(), pay.headerPolicy);
        pay.work.add(calculation);
        pay.add(
                lineFactory.line(
                        "FLAT_RATE",
                        "EARNING",
                        null,
                        null,
                        "Period flat pay",
                        BigDecimal.ONE,
                        "PERIOD",
                        calculation.amount(),
                        calculation.amount(),
                        pay.currency,
                        "PAY_PERIOD",
                        pay.period.getId()),
                from);
    }

    private void addTimeEntry(DriverPay pay, TimeEntry entry) {
        LocalDate day = entry.getDate() == null ? null : utcDate(entry.getDate());
        if (!pay.covers(day)) {
            return;
        }
        DriverPayPolicy policy = policyOn(pay, day);
        if ("HOURLY".equals(policy.getPayMethod())) {
            var calculation = workCalculator.hourly(entry, policy);
            pay.work.add(calculation);
            pay.add(
                    lineFactory.line(
                            "HOURLY",
                            "EARNING",
                            null,
                            null,
                            "Time entry " + entry.getId(),
                            calculation.eligibleQuantity(),
                            "HOUR",
                            policy.getHourlyRate(),
                            calculation.amount(),
                            pay.currency,
                            "TIME_ENTRY",
                            entry.getId()),
                    day);
        } else if ("DAILY".equals(policy.getPayMethod()) && pay.firstTime("DAILY", day, policy.getId())) {
            var calculation = workCalculator.daily(entry.getId(), policy);
            pay.work.add(calculation);
            pay.add(
                    lineFactory.line(
                            "DAILY",
                            "EARNING",
                            null,
                            null,
                            "Daily pay " + day,
                            BigDecimal.ONE,
                            "DAY",
                            calculation.amount(),
                            calculation.amount(),
                            pay.currency,
                            "TIME_ENTRY",
                            entry.getId()),
                    day);
        }
    }

    private void addExpense(DriverPay pay, Expense expense) {
        String kind = Objects.toString(expense.getType(), "").toUpperCase(Locale.ROOT);
        String category = Objects.toString(expense.getCategory(), "").toUpperCase(Locale.ROOT);
        boolean isReimbursement = "REIMBURSEMENT".equals(kind) || "REIMBURSEMENT".equals(category);
        if (!isReimbursement && !DEDUCTION_KINDS.contains(kind) && !DEDUCTION_KINDS.contains(category)) {
            return;
        }
        CurrencyGuard.requireSameCurrency(pay.currency, expense.getAmountCurrency());
        BigDecimal amount = expense.getAmountAmount();
        if (amount == null || amount.signum() < 0) {
            throw new BadRequestException(
                    "EXPENSE_PAY_VALIDATION_REQUIRED", "Explicit non-negative expense amount required");
        }
        String type = isReimbursement ? "REIMBURSEMENT" : "DEDUCTION";
        SettlementLine line = lineFactory.line(
                type,
                type,
                expense.getTrip(),
                expense.getLoad(),
                expense.getNotes() == null ? kind : expense.getNotes(),
                BigDecimal.ONE,
                "ITEM",
                amount,
                amount,
                pay.currency,
                "EXPENSE",
                expense.getId());
        line.setExpense(expense);
        pay.add(line, utcDate(expense.getExpenseDate()));
    }

    /** The day the driver's part of a trip ended, or null while it is still running. */
    private static LocalDate finishedOn(TripDriverAssignment assignment) {
        OffsetDateTime end = assignment.getEffectiveTo(),
                completed = assignment.getTrip().getCompletedAt();
        if (end == null || (completed != null && completed.isBefore(end))) {
            end = completed;
        }
        if (end == null) {
            if (assignment.getActualMiles() != null
                    && assignment.getActualMiles().signum() > 0) {
                throw new BadRequestException(
                        "ASSIGNMENT_WORK_DATE_VALIDATION_REQUIRED",
                        "Actual assignment miles require a closing/completion event");
            }
            return null;
        }
        if (assignment.getEffectiveFrom() == null || end.isBefore(assignment.getEffectiveFrom())) {
            throw new BadRequestException(
                    "ASSIGNMENT_WORK_DATE_VALIDATION_REQUIRED", "Assignment closing event precedes its start");
        }
        return utcDate(end);
    }

    static List<Load> loadsOf(Trip trip) {
        return List.copyOf(trip.getStops().stream()
                .map(TripStop::getLoad)
                .filter(Objects::nonNull)
                .collect(Collectors.toMap(Load::getId, load -> load, (first, again) -> first, LinkedHashMap::new))
                .values());
    }

    private static LocalDate utcDate(OffsetDateTime date) {
        return date.withOffsetSameInstant(ZoneOffset.UTC).toLocalDate();
    }
}
