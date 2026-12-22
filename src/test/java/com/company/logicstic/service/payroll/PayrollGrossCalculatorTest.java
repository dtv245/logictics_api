package com.company.logicstic.service.payroll;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.company.logicstic.entity.DriverSettlement;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.SettlementLine;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.CurrencyMismatchException;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PayrollGrossCalculatorTest {

    @InjectMocks
    private PayrollGrossCalculator calculator;

    private DriverSettlement settlement(String type, String net, DriverSettlement parent) {
        var s = new DriverSettlement();
        s.setId(UUID.randomUUID());
        s.setSettlementType(type);
        s.setParentSettlement(parent);
        s.setCurrency("USD");
        s.setSettlementNet(new BigDecimal(net));
        var driver = new Employee();
        driver.setId(parent == null ? UUID.randomUUID() : parent.getDriver().getId());
        s.setDriver(driver);
        return s;
    }

    private SettlementLine line(DriverSettlement s, String cls, String amount, SettlementLine source) {
        var l = new SettlementLine();
        l.setId(UUID.randomUUID());
        l.setSettlement(s);
        l.setLineClass(cls);
        l.setAmount(new BigDecimal(amount));
        l.setCurrency("USD");
        l.setTaxable(true);
        if (source != null) l.setSourceId(source.getId());
        return l;
    }

    @Test
    @DisplayName("Signed economic components cancel original without inflating gross")
    void signedEconomicComponentsCancelOriginalWithoutInflatingGross() {
        var original = settlement("ORIGINAL", "95", null);
        var reversal = settlement("REVERSAL", "-95", original);
        var earn = line(original, "EARNING", "100", null);
        var ded = line(original, "DEDUCTION", "10", null);
        var reimb = line(original, "REIMBURSEMENT", "5", null);
        var originals = List.of(earn, ded, reimb);
        var reversed = List.of(
                line(reversal, "DEDUCTION", "100", earn),
                line(reversal, "EARNING", "10", ded),
                line(reversal, "DEDUCTION", "5", reimb));
        var byId = new HashMap<UUID, SettlementLine>();
        originals.forEach(l -> byId.put(l.getId(), l));

        var result = calculator.calculate(
                List.of(original, reversal),
                id -> id.equals(original.getId()) ? originals : reversed,
                byId::get,
                "USD");
        assertEquals(0, result.gross().signum());
        assertEquals(0, result.deductions().signum());
        assertEquals(0, result.reimbursements().signum());
        assertEquals(0, result.preTaxNet().signum());
        assertTrue(result.lines().stream()
                .anyMatch(l -> l.signedAmount().compareTo(new BigDecimal("-100")) == 0
                        && l.economicClass().equals("EARNING")));
    }

    @Test
    @DisplayName("CurrencyMismatchException thrown when settlement currency does not match target currency")
    void settlementCurrencyMismatchThrows() {
        var s = settlement("ORIGINAL", "100", null);
        s.setCurrency("VND");
        var earn = line(s, "EARNING", "100", null);

        assertThrows(
                CurrencyMismatchException.class,
                () -> calculator.calculate(List.of(s), id -> List.of(earn), id -> null, "USD"));
    }

    @Test
    @DisplayName("CurrencyMismatchException thrown when settlement line currency does not match target currency")
    void lineCurrencyMismatchThrows() {
        var s = settlement("ORIGINAL", "100", null);
        var earn = line(s, "EARNING", "100", null);
        earn.setCurrency("EUR");

        assertThrows(
                CurrencyMismatchException.class,
                () -> calculator.calculate(List.of(s), id -> List.of(earn), id -> null, "USD"));
    }

    @Test
    @DisplayName("CurrencyMismatchException thrown when reversed root line currency does not match target currency")
    void reversedLineCurrencyMismatchThrows() {
        var original = settlement("ORIGINAL", "100", null);
        var reversal = settlement("REVERSAL", "-100", original);
        var earn = line(original, "EARNING", "100", null);
        earn.setCurrency("GBP");
        var revLine = line(reversal, "DEDUCTION", "100", earn);

        var byId = new HashMap<UUID, SettlementLine>();
        byId.put(earn.getId(), earn);

        assertThrows(
                CurrencyMismatchException.class,
                () -> calculator.calculate(List.of(reversal), id -> List.of(revLine), byId::get, "USD"));
    }

    @Test
    @DisplayName("Null or negative line amounts throw PAYROLL_SOURCE_INVALID")
    void nullOrNegativeLineAmountThrows() {
        var s = settlement("ORIGINAL", "100", null);
        var nullLine = line(s, "EARNING", "100", null);
        nullLine.setAmount(null);
        BadRequestException exNull = assertThrows(
                BadRequestException.class,
                () -> calculator.calculate(List.of(s), id -> List.of(nullLine), id -> null, "USD"));
        assertEquals("PAYROLL_SOURCE_INVALID", exNull.getCode());

        var negLine = line(s, "EARNING", "100", null);
        negLine.setAmount(new BigDecimal("-0.01"));
        BadRequestException exNeg = assertThrows(
                BadRequestException.class,
                () -> calculator.calculate(List.of(s), id -> List.of(negLine), id -> null, "USD"));
        assertEquals("PAYROLL_SOURCE_INVALID", exNeg.getCode());
    }

    @Test
    @DisplayName("Duplicate line IDs throw PAYROLL_SOURCE_DUPLICATE")
    void duplicateLineIdThrows() {
        var s = settlement("ORIGINAL", "200", null);
        var earn = line(s, "EARNING", "100", null);

        BadRequestException ex = assertThrows(
                BadRequestException.class,
                () -> calculator.calculate(List.of(s), id -> List.of(earn, earn), id -> null, "USD"));
        assertEquals("PAYROLL_SOURCE_DUPLICATE", ex.getCode());
    }

    @Test
    @DisplayName("Unknown line class throws PAYROLL_SOURCE_CLASS_INVALID")
    void unknownLineClassThrows() {
        var s = settlement("ORIGINAL", "100", null);
        var unknownLine = line(s, "BONUS", "100", null);

        BadRequestException ex = assertThrows(
                BadRequestException.class,
                () -> calculator.calculate(List.of(s), id -> List.of(unknownLine), id -> null, "USD"));
        assertEquals("PAYROLL_SOURCE_CLASS_INVALID", ex.getCode());
    }

    @Test
    @DisplayName("Empty settlement list returns all zero totals and empty explanation lines")
    void emptySettlementListReturnsZeroTotals() {
        var result = calculator.calculate(List.of(), id -> List.of(), id -> null, "USD");
        assertEquals(BigDecimal.ZERO, result.gross());
        assertEquals(BigDecimal.ZERO, result.deductions());
        assertEquals(BigDecimal.ZERO, result.reimbursements());
        assertEquals(BigDecimal.ZERO, result.preTaxNet());
        assertTrue(result.lines().isEmpty());
    }

    @Test
    @DisplayName("Precise calculation with fractional values and scale preservation")
    void preciseCalculationWithFractionalAmounts() {
        var s = settlement("ORIGINAL", "95.60", null);
        var earn = line(s, "EARNING", "100.25", null);
        var ded = line(s, "DEDUCTION", "10.15", null);
        var reimb = line(s, "REIMBURSEMENT", "5.50", null);
        var lines = List.of(earn, ded, reimb);

        var result = calculator.calculate(List.of(s), id -> lines, id -> null, "USD");
        assertEquals(new BigDecimal("100.25"), result.gross());
        assertEquals(new BigDecimal("10.15"), result.deductions());
        assertEquals(new BigDecimal("5.50"), result.reimbursements());
        assertEquals(new BigDecimal("95.60"), result.preTaxNet());
        assertEquals(3, result.lines().size());
    }

    @Test
    @DisplayName("Unresolved reversal does not guess from header class")
    void unresolvedReversalDoesNotGuessFromHeaderClass() {
        var original = settlement("ORIGINAL", "100", null);
        var reversal = settlement("REVERSAL", "-100", original);
        var missing = line(reversal, "DEDUCTION", "100", null);
        assertEquals(
                "PAYROLL_REVERSAL_LINEAGE_INVALID",
                assertThrows(
                                BadRequestException.class,
                                () -> calculator.calculate(
                                        List.of(reversal), id -> List.of(missing), id -> null, "USD"))
                        .getCode());
    }

    @Test
    @DisplayName("Header source reconciliation is mandatory")
    void headerSourceReconciliationIsMandatory() {
        var s = settlement("ORIGINAL", "999", null);
        var earning = line(s, "EARNING", "100", null);
        assertEquals(
                "PAYROLL_SETTLEMENT_RECONCILIATION_FAILED",
                assertThrows(
                                BadRequestException.class,
                                () -> calculator.calculate(List.of(s), id -> List.of(earning), id -> null, "USD"))
                        .getCode());
    }
}
