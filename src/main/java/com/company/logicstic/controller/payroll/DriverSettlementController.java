package com.company.logicstic.controller.payroll;

import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.dto.payroll.CalculateSettlementRequest;
import com.company.logicstic.dto.payroll.DriverSettlementView;
import com.company.logicstic.dto.payroll.SettlementAdjustmentRequest;
import com.company.logicstic.dto.payroll.SettlementReversalRequest;
import com.company.logicstic.entity.Employee;
import com.company.logicstic.exception.ForbiddenException;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.service.payroll.DriverPayEngine;
import com.company.logicstic.service.payroll.SettlementRevenueService;
import com.company.logicstic.service.payroll.SettlementRevenueService.Adjustment;
import com.company.logicstic.service.payroll.SettlementRevenueService.Impact;
import com.company.logicstic.service.payroll.SettlementRevenueService.Recalculate;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/driver-settlements")
@RequiredArgsConstructor
public class DriverSettlementController {
    private final DriverPayEngine engine;
    private final EmployeeRepository employeeRepository;
    private final SettlementRevenueService revenue;

    @PostMapping("/{id}/recalculate-revenue")
    public ResponseEntity<ApiResponse<DriverSettlementView>> recalculateRevenue(
            @PathVariable UUID id,
            @Valid @RequestBody Recalculate body,
            Authentication authentication,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(revenue.recalculate(id, body, actorId(authentication)), request));
    }

    @PostMapping("/{id}/billing-adjustments")
    public ResponseEntity<ApiResponse<Impact>> billingAdjustment(
            @PathVariable UUID id,
            @Valid @RequestBody Adjustment body,
            Authentication authentication,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(revenue.adjust(id, body, actorId(authentication)), request));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<DriverSettlementView>>> list(
            @RequestParam(required = false) UUID payPeriodId,
            @RequestParam(required = false) UUID driverId,
            @RequestParam(required = false)
                    @Pattern(
                            regexp = "DRAFT|CALCULATED|VALIDATION_REQUIRED|IN_REVIEW|APPROVED|LOCKED|"
                                    + "PAYMENT_SCHEDULED|PAID|REVERSED|CANCELLED",
                            message = "status must be a recognized settlement status")
                    String status,
            @RequestParam(required = false)
                    @Pattern(
                            regexp = "ORIGINAL|ADJUSTMENT|REVERSAL",
                            message = "settlementType must be ORIGINAL, ADJUSTMENT, or REVERSAL")
                    String settlementType,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer pageSize,
            HttpServletRequest request) {
        var pageable = PaginationValidator.pageRequest(
                page,
                pageSize,
                Sort.by("calculatedAt")
                        .descending()
                        .and(Sort.by("settlementNumber").descending()));
        var data = engine.list(payPeriodId, driverId, status, settlementType, pageable);
        return ResponseEntity.ok(ApiResponse.successPage(data, request));
    }

    @PostMapping("/calculate")
    public ResponseEntity<ApiResponse<DriverSettlementView>> calculate(
            @Valid @RequestBody CalculateSettlementRequest body, HttpServletRequest request) {
        DriverSettlementView data = engine.calculate(body.driverId(), body.payPeriodId());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(data, request));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<DriverSettlementView>> get(@PathVariable UUID id, HttpServletRequest request) {
        DriverSettlementView data = engine.get(id);
        return ResponseEntity.ok(ApiResponse.success(data, request));
    }

    @PostMapping("/{id}/submit-review")
    public ResponseEntity<ApiResponse<DriverSettlementView>> submitForReview(
            @PathVariable UUID id, Authentication authentication, HttpServletRequest request) {
        DriverSettlementView data = engine.transition(id, "IN_REVIEW", actorId(authentication));
        return ResponseEntity.ok(ApiResponse.success(data, request));
    }

    @PostMapping("/{id}/approve")
    public ResponseEntity<ApiResponse<DriverSettlementView>> approve(
            @PathVariable UUID id, Authentication authentication, HttpServletRequest request) {
        DriverSettlementView data = engine.transition(id, "APPROVED", actorId(authentication));
        return ResponseEntity.ok(ApiResponse.success(data, request));
    }

    @PostMapping("/{id}/lock")
    public ResponseEntity<ApiResponse<DriverSettlementView>> lock(
            @PathVariable UUID id, Authentication authentication, HttpServletRequest request) {
        DriverSettlementView data = engine.transition(id, "LOCKED", actorId(authentication));
        return ResponseEntity.ok(ApiResponse.success(data, request));
    }

    public record ValidationRequest(
            @NotBlank @Size(max = 1000) String reason) {}

    @PostMapping("/{id}/require-validation")
    public ResponseEntity<ApiResponse<DriverSettlementView>> requireValidation(
            @PathVariable UUID id,
            @Valid @RequestBody ValidationRequest body,
            Authentication authentication,
            HttpServletRequest request) {
        DriverSettlementView data = engine.requireValidation(id, body.reason(), actorId(authentication));
        return ResponseEntity.ok(ApiResponse.success(data, request));
    }

    @PostMapping("/{id}/resolve-validation")
    public ResponseEntity<ApiResponse<DriverSettlementView>> resolveValidation(
            @PathVariable UUID id, Authentication authentication, HttpServletRequest request) {
        DriverSettlementView data = engine.transition(id, "CALCULATED", actorId(authentication));
        return ResponseEntity.ok(ApiResponse.success(data, request));
    }

    @PostMapping("/{id}/adjustments")
    public ResponseEntity<ApiResponse<DriverSettlementView>> adjustment(
            @PathVariable UUID id, @Valid @RequestBody SettlementAdjustmentRequest body, HttpServletRequest request) {
        DriverSettlementView data = engine.createAdjustment(id, body);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(data, request));
    }

    @PostMapping("/{id}/reversal")
    public ResponseEntity<ApiResponse<DriverSettlementView>> reversal(
            @PathVariable UUID id, @Valid @RequestBody SettlementReversalRequest body, HttpServletRequest request) {
        DriverSettlementView data = engine.reverse(id, body.reason());
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(data, request));
    }

    private UUID actorId(Authentication authentication) {
        if (authentication == null
                || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getPrincipal()))
            throw new ForbiddenException("Authenticated payroll actor required");
        Employee actor = employeeRepository
                .findByEmail(authentication.getName())
                .orElseThrow(() -> new ForbiddenException("Payroll actor must map to an employee record"));
        return actor.getId();
    }
}
