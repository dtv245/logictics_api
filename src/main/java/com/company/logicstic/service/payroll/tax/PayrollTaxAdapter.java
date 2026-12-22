package com.company.logicstic.service.payroll.tax;
/** Registered adapters are selected by the immutable policy's explicit key, never country conditionals. */
public interface PayrollTaxAdapter extends PayrollTaxCalculator {
    String key();
}
