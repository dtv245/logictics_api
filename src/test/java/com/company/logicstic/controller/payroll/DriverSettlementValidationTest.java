package com.company.logicstic.controller.payroll;

import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.company.logicstic.dto.payroll.SettlementAdjustmentRequest;
import com.company.logicstic.exception.BadRequestException;
import com.company.logicstic.exception.GlobalExceptionHandler;
import com.company.logicstic.service.payroll.DriverPayEngine;
import com.company.logicstic.service.payroll.SettlementRevenueService;
import com.company.logicstic.service.system.CurrentUserService;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class DriverSettlementValidationTest {
    private final DriverPayEngine engine = mock(DriverPayEngine.class);
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        var controller = new DriverSettlementController(
                engine, mock(CurrentUserService.class), mock(SettlementRevenueService.class));
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void nullAdjustmentLineReturns400BeforeCallingPayrollEngine() throws Exception {
        UUID settlementId = UUID.randomUUID();
        mvc.perform(post("/api/driver-settlements/{id}/adjustments", settlementId)
                        .contentType("application/json")
                        .content("""
                                {"idempotencyKey":"key","reason":"correction","lines":[null]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].message").value("Adjustment line must not be null"));
        verifyNoInteractions(engine);
    }

    @Test
    void validAdjustmentLinePassesBoundaryValidation() throws Exception {
        UUID settlementId = UUID.randomUUID();
        mvc.perform(post("/api/driver-settlements/{id}/adjustments", settlementId)
                        .contentType("application/json")
                        .content("""
                                {"idempotencyKey":"key","reason":"correction","lines":[{"lineClass":"EARNING","lineType":"BONUS","description":"Bonus","amount":12.50}]}
                                """))
                .andExpect(status().isCreated());
        verify(engine).createAdjustment(eq(settlementId), any());
    }

    @Test
    void nullAndEmptyAdjustmentCollectionsReturn400BeforeCallingPayrollEngine() throws Exception {
        UUID settlementId = UUID.randomUUID();
        for (String lines : List.of("null", "[]")) {
            mvc.perform(post("/api/driver-settlements/{id}/adjustments", settlementId)
                            .contentType("application/json")
                            .content("{\"idempotencyKey\":\"key\",\"reason\":\"correction\",\"lines\":" + lines + "}"))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        }
        verifyNoInteractions(engine);
    }

    @Test
    void missingAdjustmentAmountReturns400BeforeCallingPayrollEngine() throws Exception {
        mvc.perform(post("/api/driver-settlements/{id}/adjustments", UUID.randomUUID())
                        .contentType("application/json")
                        .content("""
                                {"idempotencyKey":"key","reason":"correction","lines":[{"lineClass":"EARNING","lineType":"BONUS","description":"Bonus"}]}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field", hasItem("lines[0].amount")));
        verifyNoInteractions(engine);
    }

    @Test
    void internalServiceRejectsNullRequestAndNullAdjustmentElementWithoutNullPointerException() {
        DriverPayEngine directCall = mock(DriverPayEngine.class, CALLS_REAL_METHODS);
        UUID parentId = UUID.randomUUID();

        BadRequestException nullRequest =
                assertThrows(BadRequestException.class, () -> directCall.createAdjustment(parentId, null));
        assertEquals("ADJUSTMENT_INPUT_REQUIRED", nullRequest.getCode());

        SettlementAdjustmentRequest nullElement = new SettlementAdjustmentRequest(
                "key", "correction", Arrays.asList((SettlementAdjustmentRequest.Line) null));
        BadRequestException nullLine =
                assertThrows(BadRequestException.class, () -> directCall.createAdjustment(parentId, nullElement));
        assertEquals("ADJUSTMENT_LINE_INVALID", nullLine.getCode());

        SettlementAdjustmentRequest nullLines = new SettlementAdjustmentRequest("key", "correction", null);
        assertEquals(
                "ADJUSTMENT_INPUT_REQUIRED",
                assertThrows(BadRequestException.class, () -> directCall.createAdjustment(parentId, nullLines))
                        .getCode());

        SettlementAdjustmentRequest emptyLines = new SettlementAdjustmentRequest("key", "correction", List.of());
        assertEquals(
                "ADJUSTMENT_INPUT_REQUIRED",
                assertThrows(BadRequestException.class, () -> directCall.createAdjustment(parentId, emptyLines))
                        .getCode());
    }

    @Test
    void settlementFiltersRejectUnknownBlankAndWrongCaseValuesAtTheRequestBoundary() throws Exception {
        for (String parameter : List.of("status", "settlementType")) {
            for (String value : List.of("UNKNOWN", "", parameter.equals("status") ? "calculated" : "original")) {
                mvc.perform(get("/api/driver-settlements").param(parameter, value))
                        .andExpect(status().isBadRequest())
                        .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                        .andExpect(jsonPath("$.errors[*].field", hasItem(parameter)));
            }
        }
        verifyNoInteractions(engine);
    }

    @Test
    void settlementFilterContractValuesAndNullFiltersAreAccepted() throws Exception {
        for (String value : List.of(
                "DRAFT",
                "CALCULATED",
                "VALIDATION_REQUIRED",
                "IN_REVIEW",
                "APPROVED",
                "LOCKED",
                "PAYMENT_SCHEDULED",
                "PAID",
                "REVERSED",
                "CANCELLED")) {
            when(engine.list(isNull(), isNull(), eq(value), isNull(), any(Pageable.class)))
                    .thenReturn(Page.empty());
            mvc.perform(get("/api/driver-settlements").param("status", value)).andExpect(status().isOk());
        }
        for (String value : List.of("ORIGINAL", "ADJUSTMENT", "REVERSAL")) {
            when(engine.list(isNull(), isNull(), isNull(), eq(value), any(Pageable.class)))
                    .thenReturn(Page.empty());
            mvc.perform(get("/api/driver-settlements").param("settlementType", value))
                    .andExpect(status().isOk());
        }
        when(engine.list(isNull(), isNull(), isNull(), isNull(), any(Pageable.class)))
                .thenReturn(Page.empty());
        mvc.perform(get("/api/driver-settlements")).andExpect(status().isOk());
    }
}
