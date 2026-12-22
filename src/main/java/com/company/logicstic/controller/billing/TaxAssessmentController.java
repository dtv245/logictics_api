package com.company.logicstic.controller.billing;

import com.company.logicstic.domain.billing.TaxAssessment;
import com.company.logicstic.dto.ApiResponse;
import com.company.logicstic.dto.invoice.TaxAssessmentRequest;
import com.company.logicstic.exception.ForbiddenException;
import com.company.logicstic.repository.EmployeeRepository;
import com.company.logicstic.service.billing.TaxAssessmentService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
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
@RequestMapping("/api/invoices/tax-assessments")
@RequiredArgsConstructor
public class TaxAssessmentController {
    private final TaxAssessmentService assessments;
    private final EmployeeRepository employees;

    @PostMapping
    public ResponseEntity<ApiResponse<TaxAssessment>> capture(
            @Valid @RequestBody TaxAssessmentRequest body, Authentication auth, HttpServletRequest request) {
        if (auth == null || !auth.isAuthenticated())
            throw new ForbiddenException("Authenticated accounting actor required");
        UUID actor = employees
                .findByEmail(auth.getName())
                .orElseThrow(() -> new ForbiddenException("Accounting actor must map to tenant employee"))
                .getId();
        return ResponseEntity.ok(ApiResponse.success(assessments.capture(body, actor), request));
    }

    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<TaxAssessment>> get(@PathVariable UUID id, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(assessments.get(id), request));
    }

    @GetMapping
    public ResponseEntity<ApiResponse<List<TaxAssessment>>> list(
            @RequestParam(required = false) UUID loadId,
            @RequestParam(required = false) UUID customerId,
            HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.success(assessments.list(loadId, customerId), request));
    }
}
