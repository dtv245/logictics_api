package com.company.logicstic.service.cost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.company.logicstic.entity.Employee;
import com.company.logicstic.entity.Expense;
import com.company.logicstic.entity.Load;
import com.company.logicstic.entity.ShipmentCost;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.repository.ExpenseRepository;
import com.company.logicstic.service.calculation.ApprovedExpenseProjector;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ExpenseApprovalServiceTest {
    final ExpenseRepository expenses = mock(ExpenseRepository.class);
    final EmployeeRepository employees = mock(EmployeeRepository.class);
    final ApprovedExpenseProjector projector = mock(ApprovedExpenseProjector.class);
    final ExpenseApprovalService service =
            new ExpenseApprovalService(expenses, employees, projector, Clock.systemUTC());
    Expense expense;
    Employee actor;

    @BeforeEach
    void setup() {
        actor = new Employee();
        actor.setId(UUID.randomUUID());
        expense = new Expense();
        expense.setId(UUID.randomUUID());
        expense.setStatus("PENDING_APPROVAL");
        expense.setAmountAmount(new BigDecimal("25.00"));
        expense.setAmountCurrency("usd");
        expense.setExpenseDate(OffsetDateTime.now());
        when(employees.findByEmail("accountant@example.test")).thenReturn(Optional.of(actor));
        when(expenses.findByIdForUpdate(expense.getId())).thenReturn(Optional.of(expense));
    }

    @Test
    void approvesAndProjectsAttributedExpense() {
        Load load = new Load();
        load.setId(UUID.randomUUID());
        expense.setLoad(load);
        ShipmentCost cost = new ShipmentCost();
        cost.setId(UUID.randomUUID());
        when(projector.projectApprovedExpense(expense)).thenReturn(cost);
        var result = service.approve(expense.getId(), "accountant@example.test");
        assertEquals("APPROVED", result.status());
        assertEquals("USD", expense.getAmountCurrency());
        assertEquals(actor.getId().toString(), result.approvedBy());
        assertNotNull(result.approvedAt());
        assertEquals(cost.getId(), result.shipmentCostId());
        verify(expenses).save(expense);
        verify(projector).projectApprovedExpense(expense);
    }

    @Test
    void repeatApprovalPreservesOriginalAuditAndDoesNotSaveAgain() {
        expense.setStatus("APPROVED");
        expense.setApprovedById("original");
        var at = OffsetDateTime.now().minusDays(1);
        expense.setApprovedAt(at);
        var result = service.approve(expense.getId(), "accountant@example.test");
        assertEquals(at, result.approvedAt());
        assertEquals("original", result.approvedBy());
        verify(expenses, never()).save(any());
        verifyNoInteractions(projector);
    }

    @Test
    void rejectsRejectedExpenseWithoutProjection() {
        expense.setStatus("REJECTED");
        assertThrows(BadRequestException.class, () -> service.approve(expense.getId(), "accountant@example.test"));
        verifyNoInteractions(projector);
        verify(expenses, never()).save(any());
    }

    @Test
    void rejectsInvalidAmountBeforeApproval() {
        expense.setAmountAmount(new BigDecimal("-1"));
        assertThrows(BadRequestException.class, () -> service.approve(expense.getId(), "accountant@example.test"));
        assertEquals("PENDING_APPROVAL", expense.getStatus());
        verifyNoInteractions(projector);
    }

    @Test
    void rejectsPendingExpenseWithMandatoryReasonAndActor() {
        var result = service.reject(expense.getId(), "  Missing receipt  ", "accountant@example.test");
        assertEquals("REJECTED", result.status());
        assertEquals("Missing receipt", expense.getRejectionReason());
        assertNotNull(expense.getRejectedAt());
        assertEquals(actor.getId().toString(), expense.getRejectedById());
        verify(expenses).save(expense);
        verifyNoInteractions(projector);
    }

    @Test
    void repeatRejectionPreservesOriginalAudit() {
        expense.setStatus("REJECTED");
        expense.setRejectionReason("original");
        expense.setRejectedById("original-actor");
        service.reject(expense.getId(), "different reason", "accountant@example.test");
        assertEquals("original", expense.getRejectionReason());
        assertEquals("original-actor", expense.getRejectedById());
        verify(expenses, never()).save(any());
    }

    @Test
    void rejectionRequiresReasonAndARejectableState() {
        assertThrows(
                BadRequestException.class, () -> service.reject(expense.getId(), "   ", "accountant@example.test"));
        expense.setStatus("APPROVED");
        assertThrows(
                BadRequestException.class,
                () -> service.reject(expense.getId(), "no longer pending", "accountant@example.test"));
        verify(expenses, never()).save(any());
    }
}
