package com.company.logicstic.validation;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.company.logicstic.dto.driverprofile.CreateDriverInsuranceRequest;
import com.company.logicstic.dto.driverprofile.UpdateDriverInsuranceRequest;
import com.company.logicstic.dto.load.CreateLoadRequest;
import com.company.logicstic.dto.load.UpdateLoadRequest;
import com.company.logicstic.dto.payroll.CalculatePayrollRequest;
import com.company.logicstic.dto.payroll.DriverPayPolicyRequest;
import com.company.logicstic.dto.payroll.ManualPayrollBankReconciliationRequest;
import com.company.logicstic.dto.payroll.SettlementAdjustmentRequest;
import com.company.logicstic.dto.trip.AssignDriverRequest;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class RequestBeanValidationTest {
    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void createValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    @Test
    void settlementAdjustmentsRequireNonEmptyNonNullValidLines() {
        assertViolation(new SettlementAdjustmentRequest("key", "reason", null), "lines");
        assertViolation(new SettlementAdjustmentRequest("key", "reason", List.of()), "lines");
        assertViolation(
                new SettlementAdjustmentRequest(
                        "key", "reason", Arrays.asList((SettlementAdjustmentRequest.Line) null)),
                "lines[0]");
        assertViolation(adjustment(null), "lines[0].amount");
        assertViolation(adjustment(BigDecimal.ZERO), "lines[0].amount");
        assertViolation(adjustment(new BigDecimal("-0.0001")), "lines[0].amount");
        assertValid(adjustment(new BigDecimal("0.0001")));
        assertValid(adjustment(new BigDecimal("999999999999999.9999")));
        assertViolation(adjustment(new BigDecimal("1000000000000000.0000")), "lines[0].amount");
        assertViolation(adjustment(new BigDecimal("1.00001")), "lines[0].amount");
    }

    @Test
    void payrollSupplementsKeepNullCollectionOptionalButRejectNullElementsAndInvalidAmounts() {
        assertValid(calculate(null));
        assertViolation(calculate(Arrays.asList((CalculatePayrollRequest.Supplement) null)), "supplements[0]");
        assertValid(calculate(List.of(supplement(new BigDecimal("999999999999999.9999"), "REIMBURSEMENT"))));
        assertViolation(
                calculate(List.of(supplement(new BigDecimal("1000000000000000.0000"), "REIMBURSEMENT"))),
                "supplements[0].amount");
        assertViolation(
                calculate(List.of(supplement(new BigDecimal("1.00001"), "REIMBURSEMENT"))), "supplements[0].amount");
        assertViolation(calculate(List.of(supplement(BigDecimal.ZERO, "REIMBURSEMENT"))), "supplements[0].amount");
        assertViolation(
                calculate(List.of(supplement(new BigDecimal("-0.01"), "REIMBURSEMENT"))), "supplements[0].amount");
        assertViolation(calculate(List.of(supplement(BigDecimal.ONE, "UNKNOWN"))), "supplements[0].lineClass");
    }

    @Test
    void driverPayPolicyRatesMatchNumericColumnsWithoutChangingSignRules() {
        assertValid(policy(
                new BigDecimal("9999999999999.999999"),
                new BigDecimal("999999999999999.9999"),
                new BigDecimal("9999999999999.999999"),
                new BigDecimal("999999999999999.9999"),
                new BigDecimal("999999999999999.9999"),
                BigDecimal.ONE,
                new BigDecimal("9999999999999.999999"),
                new BigDecimal("999999999999999.9999"),
                new BigDecimal("999999999999999.9999")));
        assertViolation(
                policy(new BigDecimal("10000000000000.000000"), null, null, null, null, null, null, null, null),
                "perMileRate");
        assertViolation(
                policy(null, new BigDecimal("1000000000000000.0000"), null, null, null, null, null, null, null),
                "perLoadRate");
        assertViolation(
                policy(null, null, null, null, null, new BigDecimal("0.1234567"), null, null, null),
                "revenuePercentage");
        assertViolation(
                policy(null, null, null, null, null, null, new BigDecimal("1.0000001"), null, null), "detentionRate");
        assertViolation(policy(new BigDecimal("-0.01"), null, null, null, null, null, null, null, null), "perMileRate");
    }

    @Test
    void insuranceSalaryMatchesNumeric18Scale2ForCreateAndUpdate() {
        assertValid(insuranceCreate(null));
        assertValid(insuranceUpdate(null));
        BigDecimal max = new BigDecimal("9999999999999999.99");
        assertValid(insuranceCreate(max));
        assertValid(insuranceUpdate(max));
        assertViolation(insuranceCreate(new BigDecimal("10000000000000000.00")), "insuredSalary");
        assertViolation(insuranceUpdate(new BigDecimal("10000000000000000.00")), "insuredSalary");
        assertViolation(insuranceCreate(new BigDecimal("1.001")), "insuredSalary");
        assertViolation(insuranceUpdate(new BigDecimal("1.001")), "insuredSalary");
        assertViolation(insuranceCreate(new BigDecimal("-0.01")), "insuredSalary");
    }

    @Test
    void manualPayrollReconciliationAmountMatchesNumeric19Scale4() {
        assertValid(manualReconciliation(new BigDecimal("999999999999999.9999")));
        assertViolation(manualReconciliation(new BigDecimal("1000000000000000.0000")), "amount");
        assertViolation(manualReconciliation(new BigDecimal("1.00001")), "amount");
        assertViolation(manualReconciliation(new BigDecimal("-0.0001")), "amount");
    }

    @Test
    void aiDispatchApproveRequestEnforcesNotesSizeLimit() {
        assertValid(new com.company.logicstic.ai.dispatch.dto.AiDispatchDtos.ApproveRequest(null));
        assertValid(new com.company.logicstic.ai.dispatch.dto.AiDispatchDtos.ApproveRequest("valid notes"));
        assertValid(new com.company.logicstic.ai.dispatch.dto.AiDispatchDtos.ApproveRequest("a".repeat(2000)));
        assertViolation(
                new com.company.logicstic.ai.dispatch.dto.AiDispatchDtos.ApproveRequest("a".repeat(2001)), "notes");
    }

    @Test
    void effectiveDateRangeEnforcesChronologicalOrderAcrossRatingAndPayroll() {
        LocalDate start = LocalDate.of(2026, 1, 10);
        LocalDate validEnd = LocalDate.of(2026, 1, 20);
        LocalDate invalidEnd = LocalDate.of(2026, 1, 5);

        // RatingContractRequest
        assertValid(new com.company.logicstic.dto.rating.RatingContractRequest(UUID.randomUUID(), "USD", start, null));
        assertValid(new com.company.logicstic.dto.rating.RatingContractRequest(UUID.randomUUID(), "USD", start, start));
        assertValid(
                new com.company.logicstic.dto.rating.RatingContractRequest(UUID.randomUUID(), "USD", start, validEnd));
        assertViolation(
                new com.company.logicstic.dto.rating.RatingContractRequest(UUID.randomUUID(), "USD", start, invalidEnd),
                "effectiveTo");

        // RateRuleRequest
        assertValid(new com.company.logicstic.dto.rating.RateRuleRequest(
                1,
                null,
                null,
                null,
                null,
                null,
                null,
                null,
                "USD",
                start,
                validEnd,
                com.company.logicstic.domain.rating.RatingMethod.FLAT,
                BigDecimal.ONE,
                null,
                null,
                null,
                null));
        assertViolation(
                new com.company.logicstic.dto.rating.RateRuleRequest(
                        1,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        null,
                        "USD",
                        start,
                        invalidEnd,
                        com.company.logicstic.domain.rating.RatingMethod.FLAT,
                        BigDecimal.ONE,
                        null,
                        null,
                        null,
                        null),
                "effectiveTo");
    }

    @Test
    void loadMoneyCurrencyAndDatabaseBackedStringLimitsMatchCreateAndUpdateContracts() throws Exception {
        for (Class<?> type : List.of(CreateLoadRequest.class, UpdateLoadRequest.class)) {
            assertLoadAmount(type, new BigDecimal("123.45"), false);
            assertLoadAmount(type, new BigDecimal("0.00"), false);
            assertLoadAmount(type, new BigDecimal("-1.00"), false);
            assertLoadAmount(type, new BigDecimal("9999999999999999.99"), false);
            assertLoadAmount(type, new BigDecimal("10000000000000000.00"), true);
            assertLoadAmount(type, new BigDecimal("1.234"), true);

            assertLoadCurrency(type, "usd", false);
            assertLoadCurrency(type, "ABC", false);
            assertLoadCurrency(type, "US1", true);
            assertLoadCurrency(type, "USDX", true);
            assertLoadCurrency(type, "", true);
            assertLoadCurrency(type, null, true);

            assertOptionalStringLimit(type, "notes", 2000);
            assertOptionalStringLimit(type, "unNumber", 16);
            assertOptionalStringLimit(type, "externalSourceId", 100);
            assertOptionalStringLimit(type, "externalBrokerReference", 100);
        }
    }

    @Test
    void tripPlannedMilesMatchesNumeric12Scale3AndRemainsNullable() throws Exception {
        assertFieldValid(recordWith(AssignDriverRequest.class, "plannedMiles", null), "plannedMiles");
        assertFieldValid(
                recordWith(AssignDriverRequest.class, "plannedMiles", new BigDecimal("999999999.999")), "plannedMiles");
        assertViolation(
                recordWith(AssignDriverRequest.class, "plannedMiles", new BigDecimal("1000000000.000")),
                "plannedMiles");
        assertViolation(
                recordWith(AssignDriverRequest.class, "plannedMiles", new BigDecimal("1.0001")), "plannedMiles");
    }

    private static SettlementAdjustmentRequest adjustment(BigDecimal amount) {
        return new SettlementAdjustmentRequest(
                "key",
                "reason",
                List.of(new SettlementAdjustmentRequest.Line("EARNING", "BONUS", "Bonus", amount, null, null)));
    }

    private static CalculatePayrollRequest calculate(List<CalculatePayrollRequest.Supplement> supplements) {
        return new CalculatePayrollRequest(
                "key",
                UUID.randomUUID(),
                "USD",
                LocalDate.of(2026, 11, 7),
                List.of(UUID.randomUUID()),
                null,
                null,
                supplements);
    }

    private static CalculatePayrollRequest.Supplement supplement(BigDecimal amount, String lineClass) {
        return new CalculatePayrollRequest.Supplement(
                UUID.randomUUID(), UUID.randomUUID(), lineClass, "Supplement", amount);
    }

    private static DriverPayPolicyRequest policy(
            BigDecimal perMile,
            BigDecimal perLoad,
            BigDecimal hourly,
            BigDecimal daily,
            BigDecimal flat,
            BigDecimal percentage,
            BigDecimal detention,
            BigDecimal layover,
            BigDecimal stopPay) {
        return new DriverPayPolicyRequest(
                "POLICY",
                "Policy",
                null,
                "PER_MILE",
                perMile,
                perLoad,
                hourly,
                daily,
                flat,
                percentage,
                "LOADED",
                "LINEHAUL",
                detention,
                0,
                1,
                layover,
                stopPay,
                "USD",
                LocalDate.of(2026, 1, 1),
                null);
    }

    private static CreateDriverInsuranceRequest insuranceCreate(BigDecimal salary) {
        return new CreateDriverInsuranceRequest(
                null, null, null, LocalDate.of(2026, 1, 1), null, null, null, null, salary, null, null);
    }

    private static UpdateDriverInsuranceRequest insuranceUpdate(BigDecimal salary) {
        return new UpdateDriverInsuranceRequest(
                null, null, null, LocalDate.of(2026, 1, 1), null, null, null, null, salary, null, null, true);
    }

    private static ManualPayrollBankReconciliationRequest manualReconciliation(BigDecimal amount) {
        return new ManualPayrollBankReconciliationRequest(
                "idempotency",
                UUID.randomUUID(),
                "BANK",
                "transaction",
                amount,
                "USD",
                "SUCCEEDED",
                "counterparty",
                "evidence",
                "reason",
                OffsetDateTime.parse("2026-11-07T10:00:00Z"));
    }

    private static void assertValid(Object request) {
        assertTrue(
                validator.validate(request).isEmpty(), () -> "Unexpected violations: " + validator.validate(request));
    }

    private static void assertLoadAmount(Class<?> type, BigDecimal amount, boolean invalid) throws Exception {
        Object request = recordWith(type, "deliveryCostAmount", amount);
        if (invalid) assertViolation(request, "deliveryCostAmount");
        else assertFieldValid(request, "deliveryCostAmount");
    }

    private static void assertLoadCurrency(Class<?> type, String currency, boolean invalid) throws Exception {
        Object request = recordWith(type, "deliveryCostCurrency", currency);
        if (invalid) assertViolation(request, "deliveryCostCurrency");
        else assertFieldValid(request, "deliveryCostCurrency");
    }

    private static void assertOptionalStringLimit(Class<?> type, String field, int max) throws Exception {
        assertFieldValid(recordWith(type, field, null), field);
        assertFieldValid(recordWith(type, field, "x".repeat(max)), field);
        assertViolation(recordWith(type, field, "x".repeat(max + 1)), field);
    }

    private static <T> T recordWith(Class<T> type, String field, Object value) throws Exception {
        RecordComponent[] components = type.getRecordComponents();
        Class<?>[] parameterTypes = new Class<?>[components.length];
        Object[] arguments = new Object[components.length];
        for (int i = 0; i < components.length; i++) {
            RecordComponent component = components[i];
            parameterTypes[i] = component.getType();
            arguments[i] = component.getName().equals(field) ? value : defaultValue(component.getType());
        }
        return type.getDeclaredConstructor(parameterTypes).newInstance(arguments);
    }

    private static Object defaultValue(Class<?> type) {
        if (!type.isPrimitive()) return null;
        if (type == boolean.class) return false;
        if (type == byte.class) return (byte) 0;
        if (type == short.class) return (short) 0;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0F;
        if (type == double.class) return 0D;
        if (type == char.class) return '\0';
        throw new IllegalArgumentException("Unsupported primitive type: " + type);
    }

    private static void assertFieldValid(Object request, String field) {
        assertTrue(
                validator.validate(request).stream()
                        .noneMatch(violation ->
                                violation.getPropertyPath().toString().equals(field)),
                () -> "Unexpected violation for " + field + ": " + validator.validate(request));
    }

    private static void assertViolation(Object request, String pathPrefix) {
        assertFalse(
                validator.validate(request).stream()
                        .noneMatch(violation ->
                                violation.getPropertyPath().toString().startsWith(pathPrefix)),
                () -> "Expected a validation violation for " + pathPrefix + ", got " + validator.validate(request));
    }
}
