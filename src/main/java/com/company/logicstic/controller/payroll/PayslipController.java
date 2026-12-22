package com.company.logicstic.controller.payroll;

import com.company.logicstic.dto.payroll.PayslipView;
import com.company.logicstic.service.payroll.PayrollActorResolver;
import com.company.logicstic.service.payroll.PayslipService;
import com.company.logicstic.service.system.CurrentUserService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class PayslipController {

    private final PayslipService payslips;
    private final CurrentUserService currentUser;
    private final PayrollActorResolver actorResolver;

    @PostMapping("/api/payroll/runs/{id}/payslips")
    public List<PayslipView> issue(@PathVariable UUID id) {
        return payslips.issue(id, currentUser.requireEmployeeId());
    }

    @GetMapping("/api/payslips/{id}")
    public PayslipView get(@PathVariable UUID id, Authentication authentication) {
        return payslips.get(id, currentUser.requireEmployeeId(), actorResolver.hasPayrollRole(authentication));
    }

    @GetMapping(value = "/api/payslips/{id}/pdf", produces = "application/pdf")
    public ResponseEntity<byte[]> pdf(@PathVariable UUID id, Authentication authentication) {
        var body = payslips.pdf(id, currentUser.requireEmployeeId(), actorResolver.hasPayrollRole(authentication));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"payslip-" + id + ".pdf\"")
                .header(HttpHeaders.CACHE_CONTROL, "private, no-store")
                .contentType(MediaType.APPLICATION_PDF)
                .body(body);
    }
}
