package com.company.logicstic.service.payroll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;

import com.company.logicstic.common.FinancialRoundingPolicy;
import com.company.logicstic.entity.AccessorialCharge;
import com.company.logicstic.entity.DriverPayPolicy;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.Expense;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.PayPeriod;
import com.company.logicstic.entity.SettlementLine;
import com.company.logicstic.entity.TimeEntry;
import com.company.logicstic.entity.Trip;
import com.company.logicstic.entity.TripDriverAssignment;
import com.company.logicstic.entity.TripStop;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.CurrencyMismatchException;
import com.company.logicstic.repository.AccessorialChargeRepository;
import com.company.logicstic.repository.DriverPayPolicyRepository;
import com.company.logicstic.repository.ExpenseRepository;
import com.company.logicstic.repository.InvoiceRepository;
import com.company.logicstic.repository.TimeEntryRepository;
import com.company.logicstic.repository.TripDriverAssignmentRepository;
import com.company.logicstic.repository.TripRepository;
import com.company.logicstic.repository.TripStopRepository;
import com.company.logicstic.service.calculation.InvoiceReconciliationService;
import com.company.logicstic.service.calculation.TestRoundingPolicies;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DriverPayLineCalculatorTest {

    @Mock
    private DriverPayPolicyRepository policyRepository;

    @Mock
    private TripDriverAssignmentRepository assignmentRepository;

    @Mock
    private TimeEntryRepository timeEntryRepository;

    @Mock
    private AccessorialChargeRepository accessorialRepository;

    @Mock
    private ExpenseRepository expenseRepository;

    @Mock
    private InvoiceRepository invoiceRepository;

    @Mock
    private TripRepository tripRepository;

    @Mock
    private TripStopRepository stopRepository;

    @Mock
    private InvoiceReconciliationService invoiceReconciliation;

    private final Employee driver = new Employee();
    private final PayPeriod november = new PayPeriod();
    private final List<DriverPayPolicy> policies = new ArrayList<>();
    private final List<TripDriverAssignment> assignments = new ArrayList<>();
    private final List<TimeEntry> timeEntries = new ArrayList<>();
    private final List<Expense> expenses = new ArrayList<>();
    private DriverPayLineCalculator calculator;

    @BeforeEach
    void setUp() {
        driver.setId(UUID.randomUUID());
        november.setId(UUID.randomUUID());
        november.setStartDate(LocalDate.of(2026, 11, 1));
        november.setEndDate(LocalDate.of(2026, 11, 30));
        lenient()
                .when(policyRepository.findDriverPoliciesAt(eq(driver.getId()), any()))
                .thenAnswer(call -> policies.stream()
                        .filter(policy -> !policy.getEffectiveFrom().isAfter(call.getArgument(1)))
                        .sorted(Comparator.comparing(DriverPayPolicy::getEffectiveFrom)
                                .reversed())
                        .toList());
        lenient()
                .when(assignmentRepository.findAssignmentsForDriverPeriod(eq(driver.getId()), any(), any()))
                .thenReturn(assignments);
        lenient()
                .when(timeEntryRepository.findByEmployeeIdAndDateGreaterThanEqualAndDateLessThan(
                        eq(driver.getId()), any(), any()))
                .thenReturn(timeEntries);
        lenient()
                .when(expenseRepository.findApprovedByEmployeeAndPeriod(eq(driver.getId()), any(), any()))
                .thenReturn(expenses);
        FinancialRoundingPolicy rounding = TestRoundingPolicies.standard();
        calculator = new DriverPayLineCalculator(
                new DriverPayPolicyResolver(policyRepository),
                new MileagePayCalculator(rounding),
                new WorkPayCalculator(rounding),
                new PercentagePayCalculator(rounding, invoiceReconciliation),
                new AccessorialDriverPayCalculator(assignmentRepository, stopRepository, rounding),
                new SettlementLineFactory(rounding),
                assignmentRepository,
                timeEntryRepository,
                accessorialRepository,
                expenseRepository,
                invoiceRepository,
                tripRepository);
    }

    @Test
    void eachTripIsPaidByThePolicyInForceOnTheDayItEnded() {
        policy("PER_MILE", "2026-11-01", "2026-11-07").setPerMileRate(new BigDecimal("0.655"));
        policy("PER_LOAD", "2026-11-08", null).setPerLoadRate(new BigDecimal("125"));
        assign(trip(load()), "2026-11-02", "2026-11-07").setActualMiles(new BigDecimal("100"));
        assign(trip(load()), "2026-11-07", "2026-11-08");

        DriverPay pay = calculate();

        assertThat(pay.lines)
                .extracting(SettlementLine::getLineType, SettlementLine::getAmount, SettlementLine::getBusinessDate)
                .containsExactly(
                        tuple("MILEAGE", new BigDecimal("65.50"), LocalDate.of(2026, 11, 7)),
                        tuple("LOAD", new BigDecimal("125.00"), LocalDate.of(2026, 11, 8)));
        assertThat(pay.eligibleMiles()).isEqualByComparingTo("100");
        assertThat(pay.mileagePay()).isEqualByComparingTo("65.50");
        assertThat(pay.loadPay()).isEqualByComparingTo("125");
    }

    @Test
    void aLoadCarriedByTwoTripsIsPaidOnce() {
        policy("PER_LOAD", "2026-11-01", null).setPerLoadRate(new BigDecimal("125"));
        Load first = load(), shared = load(), last = load();
        Trip outbound = trip(first, shared, shared), inbound = trip(shared, last);
        assign(outbound, "2026-11-02", "2026-11-03");
        assign(inbound, "2026-11-04", "2026-11-05");

        assertThat(calculate().lines)
                .extracting(SettlementLine::getTrip, SettlementLine::getLoad)
                .containsExactly(tuple(outbound, first), tuple(outbound, shared), tuple(inbound, last));
    }

    @Test
    void aTripThatEndsAfterThePeriodPaysOnlyItsChargesOfThePeriod() {
        policy("PER_LOAD", "2026-11-01", null).setPerLoadRate(new BigDecimal("125"));
        Load load = load();
        Trip trip = trip(load);
        TripDriverAssignment assignment = assign(trip, "2026-11-29", "2026-12-02");
        AccessorialCharge november = charge(trip, "2026-11-30", "40"), december = charge(trip, "2026-12-01", "50");
        lenient().when(accessorialRepository.findByTripId(trip.getId())).thenReturn(List.of(november, december));
        lenient().when(accessorialRepository.findByLoadId(load.getId())).thenReturn(List.of(november));
        lenient()
                .when(assignmentRepository.findByTripIdOrderByEffectiveFromDesc(trip.getId()))
                .thenReturn(List.of(assignment));
        lenient().when(tripRepository.findById(trip.getId())).thenReturn(Optional.of(trip));

        assertThat(calculate().lines)
                .extracting(SettlementLine::getLineType, SettlementLine::getAccessorialCharge)
                .containsExactly(tuple("ACCESSORIAL", november));
    }

    @Test
    void dailyPayCountsDaysAndHourlyPayCountsHours() {
        policy("DAILY", "2026-11-01", "2026-11-15").setDailyRate(new BigDecimal("150"));
        policy("HOURLY", "2026-11-16", null).setHourlyRate(new BigDecimal("20"));
        timeEntry("2026-11-10T06:00:00Z", "4");
        timeEntry("2026-11-10T14:00:00Z", "4");
        timeEntry("2026-11-11T06:00:00Z", "8");
        timeEntry("2026-11-16T06:00:00Z", "7.5");

        DriverPay pay = calculate();

        assertThat(pay.lines)
                .extracting(SettlementLine::getLineType, SettlementLine::getAmount, SettlementLine::getBusinessDate)
                .containsExactly(
                        tuple("DAILY", new BigDecimal("150.00"), LocalDate.of(2026, 11, 10)),
                        tuple("DAILY", new BigDecimal("150.00"), LocalDate.of(2026, 11, 11)),
                        tuple("HOURLY", new BigDecimal("150.00"), LocalDate.of(2026, 11, 16)));
        assertThat(pay.eligibleHours()).isEqualByComparingTo("7.5");
    }

    @Test
    void aPolicyThatStartsDuringThePeriodIsFoundThroughTheWork() {
        DriverPayPolicy policy = policy("HOURLY", "2026-11-10", null);
        policy.setHourlyRate(new BigDecimal("20"));
        assertThatThrownBy(this::calculate)
                .isInstanceOfSatisfying(
                        BadRequestException.class,
                        error -> assertThat(error.getCode()).isEqualTo("DRIVER_PAY_POLICY_UNAVAILABLE"));

        timeEntry("2026-11-12T06:00:00Z", "8");

        assertThat(calculate().headerPolicy).isSameAs(policy);
    }

    @Test
    void aFlatRateIsPaidOnceAndMustCoverThePeriodStart() {
        DriverPayPolicy policy = policy("FLAT_RATE", "2026-10-01", null);
        policy.setFlatRate(new BigDecimal("1000"));
        assign(trip(load()), "2026-11-02", "2026-11-03");
        timeEntry("2026-11-12T06:00:00Z", "8");

        assertThat(calculate().lines)
                .extracting(SettlementLine::getLineType, SettlementLine::getAmount, SettlementLine::getSourceId)
                .containsExactly(tuple("FLAT_RATE", new BigDecimal("1000.00"), november.getId()));

        policy.setEffectiveFrom(LocalDate.of(2026, 11, 2));
        assertThatThrownBy(this::calculate)
                .isInstanceOfSatisfying(
                        BadRequestException.class,
                        error -> assertThat(error.getCode()).isEqualTo("FLAT_PAY_VALIDATION_REQUIRED"));
    }

    @Test
    void expensesAreReimbursedOrDeductedByTheirTypeOrCategory() {
        policy("PER_LOAD", "2026-11-01", null).setPerLoadRate(new BigDecimal("125"));
        expense("REIMBURSEMENT", null, "50");
        expense("OTHER", "penalty", "5.5");
        expense("FUEL", "FUEL", "500");

        assertThat(calculate().lines)
                .extracting(SettlementLine::getLineClass, SettlementLine::getAmount)
                .containsExactly(
                        tuple("REIMBURSEMENT", new BigDecimal("50.00")), tuple("DEDUCTION", new BigDecimal("5.50")));

        expense("ADVANCE", null, "-1");
        assertThatThrownBy(this::calculate)
                .isInstanceOfSatisfying(
                        BadRequestException.class,
                        error -> assertThat(error.getCode()).isEqualTo("EXPENSE_PAY_VALIDATION_REQUIRED"));
    }

    @Test
    void policiesInTwoCurrenciesAreNotAddedUp() {
        policy("PER_LOAD", "2026-11-01", "2026-11-07").setPerLoadRate(new BigDecimal("125"));
        DriverPayPolicy canadian = policy("PER_LOAD", "2026-11-08", null);
        canadian.setPerLoadRate(new BigDecimal("150"));
        canadian.setCurrency("CAD");
        assign(trip(load()), "2026-11-09", "2026-11-10");

        assertThatThrownBy(this::calculate).isInstanceOf(CurrencyMismatchException.class);
    }

    private DriverPay calculate() {
        return calculator.calculate(driver.getId(), november);
    }

    private DriverPayPolicy policy(String method, String from, String through) {
        DriverPayPolicy policy = new DriverPayPolicy();
        policy.setId(UUID.randomUUID());
        policy.setPolicyCode(method + from);
        policy.setPolicyVersion(1);
        policy.setPayMethod(method);
        policy.setMileageBasis("ACTUAL_ALL_MILES");
        policy.setCurrency("USD");
        policy.setEffectiveFrom(LocalDate.parse(from));
        policy.setEffectiveTo(through == null ? null : LocalDate.parse(through));
        policies.add(policy);
        return policy;
    }

    private Load load() {
        Load load = new Load();
        load.setId(UUID.randomUUID());
        return load;
    }

    private Trip trip(Load... loads) {
        Trip trip = new Trip();
        trip.setId(UUID.randomUUID());
        trip.setStops(Arrays.stream(loads)
                .map(load -> {
                    TripStop stop = new TripStop();
                    stop.setTrip(trip);
                    stop.setLoad(load);
                    return stop;
                })
                .toList());
        return trip;
    }

    private TripDriverAssignment assign(Trip trip, String from, String through) {
        TripDriverAssignment assignment = new TripDriverAssignment();
        assignment.setId(UUID.randomUUID());
        assignment.setTrip(trip);
        assignment.setDriver(driver);
        assignment.setEffectiveFrom(noon(from));
        assignment.setEffectiveTo(noon(through));
        assignments.add(assignment);
        return assignment;
    }

    private void timeEntry(String date, String hours) {
        TimeEntry entry = new TimeEntry();
        entry.setId(UUID.randomUUID());
        entry.setDate(OffsetDateTime.parse(date));
        entry.setTotalHours(new BigDecimal(hours));
        timeEntries.add(entry);
    }

    private AccessorialCharge charge(Trip trip, String day, String amount) {
        AccessorialCharge charge = new AccessorialCharge();
        charge.setId(UUID.randomUUID());
        charge.setTrip(trip);
        charge.setStatus("APPROVED");
        charge.setCurrency("USD");
        charge.setDriverPayAmount(new BigDecimal(amount));
        charge.setOccurredAt(noon(day));
        return charge;
    }

    private void expense(String type, String category, String amount) {
        Expense expense = new Expense();
        expense.setId(UUID.randomUUID());
        expense.setType(type);
        expense.setCategory(category);
        expense.setAmountAmount(new BigDecimal(amount));
        expense.setAmountCurrency("USD");
        expense.setExpenseDate(noon("2026-11-20"));
        expenses.add(expense);
    }

    private static OffsetDateTime noon(String day) {
        return OffsetDateTime.parse(day + "T12:00:00Z");
    }
}
