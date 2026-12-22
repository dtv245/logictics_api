package com.company.logicstic.mapper;

import com.company.logicstic.dto.driverprofile.DriverBankAccountSensitiveView;
import com.company.logicstic.dto.driverprofile.DriverBankAccountView;
import com.company.logicstic.entity.DriverBankAccount;
import java.util.UUID;
import org.springframework.stereotype.Component;

@Component
public class DriverBankAccountMapper {

    public DriverBankAccountView toView(DriverBankAccount account) {
        UUID employeeId = account.getEmployee().getId();
        return new DriverBankAccountView(
                account.getId(),
                employeeId,
                account.getBankName(),
                mask(account.getAccountNumber()),
                account.getAccountHolderName(),
                account.isPrimary(),
                account.isActive(),
                account.getCreatedAt(),
                account.getLastModifiedAt());
    }

    public DriverBankAccountSensitiveView toSensitiveView(DriverBankAccount account) {
        UUID employeeId = account.getEmployee().getId();
        return new DriverBankAccountSensitiveView(
                account.getId(),
                employeeId,
                account.getBankName(),
                account.getAccountNumber(),
                account.getAccountHolderName(),
                account.isPrimary(),
                account.isActive(),
                account.getCreatedAt(),
                account.getLastModifiedAt());
    }

    private static String mask(String value) {
        if (value == null || value.isBlank()) return null;
        return value.length() <= 4 ? "****" : "****" + value.substring(value.length() - 4);
    }
}
