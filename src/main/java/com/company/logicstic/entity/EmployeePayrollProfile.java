package com.company.logicstic.entity;

import com.company.logicstic.domain.payroll.WorkerClassification;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "employee_payroll_profiles")
@Getter
@Setter
@NoArgsConstructor
public class EmployeePayrollProfile {
    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "employee_id", nullable = false)
    private Employee employee;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "jurisdiction_id")
    private PayrollJurisdictionEntity jurisdiction;

    @Enumerated(EnumType.STRING)
    @Column(name = "worker_classification", nullable = false, length = 30)
    private WorkerClassification workerClassification;

    @Column(name = "effective_from", nullable = false)
    private LocalDate effectiveFrom;

    @Column(name = "effective_to")
    private LocalDate effectiveTo;

    @Column(name = "profile_version", nullable = false)
    private Integer profileVersion;

    @Column(nullable = false)
    private Boolean active;
}
