package com.company.logicstic.service.payroll.tax;

import com.company.logicstic.domain.payroll.PayrollPolicy;

public interface PayrollTaxCalculator {
    PayrollTaxResult calculate(PayrollTaxContext context, PayrollPolicy policy);
}
