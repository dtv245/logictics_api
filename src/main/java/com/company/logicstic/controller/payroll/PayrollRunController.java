package com.company.logicstic.controller.payroll;

import com.company.logicstic.dto.payroll.CalculatePayrollRequest;
import com.company.logicstic.dto.payroll.PayrollRunView;
import com.company.logicstic.service.payroll.PayrollCalculationService;
import com.company.logicstic.service.payroll.PayrollWorkflowService;
import com.company.logicstic.service.system.CurrentUserService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payroll/runs")
@RequiredArgsConstructor
public class PayrollRunController {
    private final PayrollCalculationService calculation;
    private final PayrollWorkflowService workflow;
    private final CurrentUserService currentUser;

    @PostMapping("/calculate")
    public PayrollRunView calculate(@Valid @RequestBody CalculatePayrollRequest request) {
        return calculation.calculate(request);
    }

    @PostMapping("/{id}/recalculate")
    public PayrollRunView recalculate(@PathVariable UUID id) {
        return calculation.recalculate(id);
    }

    @GetMapping("/{id}")
    public PayrollRunView get(@PathVariable UUID id) {
        return calculation.get(id);
    }

    @PostMapping("/{id}/submit-review")
    public PayrollRunView review(@PathVariable UUID id) {
        return workflow.transition(id, "IN_REVIEW", currentUser.requireEmployeeId());
    }

    @PostMapping("/{id}/approve")
    public PayrollRunView approve(@PathVariable UUID id) {
        return workflow.transition(id, "APPROVED", currentUser.requireEmployeeId());
    }

    @PostMapping("/{id}/lock")
    public PayrollRunView lock(@PathVariable UUID id) {
        return workflow.transition(id, "LOCKED", currentUser.requireEmployeeId());
    }
}
