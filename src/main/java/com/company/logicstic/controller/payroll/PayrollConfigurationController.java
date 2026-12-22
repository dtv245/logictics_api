package com.company.logicstic.controller.payroll;

import com.company.logicstic.domain.payroll.PayrollJurisdiction;
import com.company.logicstic.domain.payroll.PayrollPolicy;
import com.company.logicstic.dto.payroll.PayrollConfigurationRequests.Policy;
import com.company.logicstic.dto.payroll.PayrollConfigurationRequests.Profile;
import com.company.logicstic.dto.payroll.PayrollConfigurationRequests.ProfileView;
import com.company.logicstic.dto.payroll.PayrollConfigurationRequests.TenantDefault;
import com.company.logicstic.service.payroll.policy.PayrollConfigurationService;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/payroll/configuration")
@RequiredArgsConstructor
public class PayrollConfigurationController {
    private final PayrollConfigurationService configuration;

    @PutMapping("/tenant-default")
    public PayrollJurisdiction tenant(@Valid @RequestBody TenantDefault request) {
        return configuration.setTenantDefault(request.jurisdiction());
    }

    @PostMapping("/employees/{id}/profiles")
    public ProfileView profile(@PathVariable UUID id, @Valid @RequestBody Profile request) {
        return configuration.appendProfile(id, request);
    }

    @PostMapping("/policy-versions")
    public PayrollPolicy policy(@Valid @RequestBody Policy request) {
        return configuration.appendPolicy(request);
    }
}
