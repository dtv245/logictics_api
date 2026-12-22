package com.company.logicstic.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "payroll_jurisdictions")
@Getter
@Setter
@NoArgsConstructor
public class PayrollJurisdictionEntity {
    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(name = "country_code", nullable = false, length = 2)
    private String countryCode;

    @Column(name = "subdivision_code", length = 80)
    private String subdivisionCode;

    @Column(name = "locality_code", length = 120)
    private String localityCode;

    public com.company.logicstic.domain.payroll.PayrollJurisdiction toDomain() {
        return new com.company.logicstic.domain.payroll.PayrollJurisdiction(countryCode, subdivisionCode, localityCode);
    }
}
