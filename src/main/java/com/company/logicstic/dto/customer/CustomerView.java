package com.company.logicstic.dto.customer;

import com.company.logicstic.entity.Customer;
import java.time.OffsetDateTime;
import java.util.UUID;

public record CustomerView(
        UUID id,
        String name,
        String email,
        String phone,
        String status,
        String notes,
        String taxId,
        Boolean isVatExempt,
        String addressLine1,
        String addressLine2,
        String addressCity,
        String addressState,
        String addressZipCode,
        String addressCountry,
        Integer paymentTermsDays,
        String defaultCurrency,
        OffsetDateTime createdAt,
        String code,
        String contactName,
        String contactPhone) {
    public static CustomerView from(Customer c) {
        return new CustomerView(
                c.getId(),
                c.getName(),
                c.getEmail(),
                c.getPhone(),
                c.getStatus(),
                c.getNotes(),
                c.getTaxId(),
                c.getIsVatExempt(),
                c.getAddressLine1(),
                c.getAddressLine2(),
                c.getAddressCity(),
                c.getAddressState(),
                c.getAddressZipCode(),
                c.getAddressCountry(),
                c.getPaymentTermsDays(),
                c.getDefaultCurrency(),
                c.getCreatedAt(),
                c.getCode(),
                c.getContactName(),
                c.getContactPhone());
    }
}
