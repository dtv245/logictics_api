package com.company.logicstic.tenancy;

public record TenantRegistryRecord(
        String tenantId,
        String dbUrl,
        String dbUsername,
        String encryptedDbPassword,
        String status) {
}
