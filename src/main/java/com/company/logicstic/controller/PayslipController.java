package com.company.logicstic.controller;

import com.company.logicstic.common.PaginationHeaders;
import com.company.logicstic.common.PaginationValidator;
import com.company.logicstic.dto.payroll.PayslipView;
import com.company.logicstic.service.payroll.PayrollActorResolver;
import com.company.logicstic.service.payroll.PayslipService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PayslipController {

    private final PayslipService payslips;
    private final PayrollActorResolver actorResolver;

    @PostMapping("/api/payroll/runs/{id}/payslips")
    public List<PayslipView> issue(@PathVariable UUID id, Authentication authentication) {
        return payslips.issue(id, actorResolver.requireActor(authentication));
    }

    @GetMapping("/api/driver/me/payslips")
    public ResponseEntity<List<PayslipView>> mine(
            Authentication authentication,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "20") Integer pageSize) {
        var pageable = PaginationValidator.pageRequest(page, pageSize, Sort.by("issuedAt").descending());
        var result = payslips.mine(actorResolver.requireActor(authentication), pageable);
        return ResponseEntity.ok()
                .headers(PaginationHeaders.from(result))
                .body(result.getContent());
    }

    @GetMapping("/api/payslips/{id}")
    public PayslipView get(@PathVariable UUID id, Authentication authentication) {
        return payslips.get(id, actorResolver.requireActor(authentication),
                actorResolver.hasPayrollRole(authentication));
    }

    @GetMapping(value = "/api/payslips/{id}/pdf", produces = "application/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable UUID id, Authentication authentication) {
        var body = payslips.pdf(id, actorResolver.requireActor(authentication),
                actorResolver.hasPayrollRole(authentication));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"payslip-" + id + ".pdf\"")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .contentType(MediaType.APPLICATION_PDF)
                .body(body);
    }
}
