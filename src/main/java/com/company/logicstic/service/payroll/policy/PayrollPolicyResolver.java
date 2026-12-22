package com.company.logicstic.service.payroll.policy;

import com.company.logicstic.domain.payroll.PayrollJurisdiction;
import com.company.logicstic.domain.payroll.PayrollPolicy;
import com.company.logicstic.domain.payroll.WorkerClassification;
import java.time.LocalDate;

public interface PayrollPolicyResolver {
    PayrollPolicy resolve(
            PayrollJurisdiction jurisdiction, WorkerClassification workerClassification, LocalDate effectiveDate);
}
