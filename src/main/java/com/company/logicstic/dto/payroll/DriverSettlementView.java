package com.company.logicstic.dto.payroll;

import com.company.logicstic.common.PersonNames;
import com.company.logicstic.domain.payroll.SettlementActions;
import com.company.logicstic.entity.DriverSettlement;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

public record DriverSettlementView(
        UUID id,
        String settlementNumber,
        UUID driverId,
        UUID payPeriodId,
        String settlementType,
        String status,
        String currency,
        BigDecimal grossEarnings,
        BigDecimal reimbursementAmount,
        BigDecimal deductionAmount,
        BigDecimal settlementNet,
        OffsetDateTime calculatedAt,
        OffsetDateTime approvedAt,
        OffsetDateTime lockedAt,
        List<SettlementLineView> lines,
        UUID parentSettlementId,
        Integer sequenceNumber,
        UUID policyId,
        Integer policyVersion,
        String validationReason,
        String driverName,
        String payPeriodCode,
        /** Settlement commands accepted in the current status; see SettlementActions. */
        List<String> allowedActions) {
    public static DriverSettlementView from(DriverSettlement s, List<SettlementLineView> lines) {
        String driverName = s.getDriver() != null
                ? PersonNames.fullName(
                        s.getDriver().getFirstName(), s.getDriver().getLastName())
                : null;
        String payPeriodCode = s.getPayPeriod() != null ? s.getPayPeriod().getPeriodCode() : null;
        return new DriverSettlementView(
                s.getId(),
                s.getSettlementNumber(),
                s.getDriver().getId(),
                s.getPayPeriod().getId(),
                s.getSettlementType(),
                s.getStatus(),
                s.getCurrency(),
                SettlementLineView.displayMoney(s.getGrossEarnings(), s.getCurrency()),
                SettlementLineView.displayMoney(s.getReimbursementAmount(), s.getCurrency()),
                SettlementLineView.displayMoney(s.getDeductionAmount(), s.getCurrency()),
                SettlementLineView.displayMoney(s.getSettlementNet(), s.getCurrency()),
                s.getCalculatedAt(),
                s.getApprovedAt(),
                s.getLockedAt(),
                lines,
                s.getParentSettlement() == null ? null : s.getParentSettlement().getId(),
                s.getSequenceNumber(),
                s.getPayPolicy().getId(),
                s.getPayPolicyVersion(),
                s.getValidationReason(),
                driverName,
                payPeriodCode,
                SettlementActions.allowedFor(s.getStatus()));
    }
}
