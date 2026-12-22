package com.company.logicstic.entity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import java.math.BigDecimal;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity @Table(name="tenant_payroll_settings") @Getter @Setter @NoArgsConstructor
public class TenantPayrollSettings {
 @Id @Column(nullable=false,updatable=false) private Integer id;
 @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="default_jurisdiction_id") private PayrollJurisdictionEntity defaultJurisdiction;
}
