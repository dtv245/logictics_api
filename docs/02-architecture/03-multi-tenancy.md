# Multi-tenancy database-per-tenant

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Multi-tenancy database-per-tenant |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Implemented] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

```mermaid
sequenceDiagram
 Client->>TenantJwtClaimFilter: JWT tenant claim
 TenantJwtClaimFilter->>TenantContext: setTenantId
 TenantJwtClaimFilter->>TenantDataSourceService: ensureTenantDataSource
 TenantDataSourceService->>TenantRegistryService: findActiveTenant
 TenantDataSourceService->>TenantRoutingDataSource: register Hikari pool
 TenantRoutingDataSource->>TenantContext: requireTenantId
 TenantJwtClaimFilter->>TenantContext: clear finally
```

[Implemented] Filter chỉ bật khi app.tenancy.enabled=true; JwtAuthenticationToken thiếu claim trả 403; registry active được tra trước cả khi pool đã cache; router không fallback. `src/main/java/com/company/logicstic/config/TenantJwtClaimFilter.java :: doFilterInternal`, `src/main/java/com/company/logicstic/service/TenantDataSourceService.java :: ensureTenantDataSource`, `src/main/java/com/company/logicstic/config/TenantRoutingDataSource.java :: determineTargetDataSource`.

Provisioning → migration → Hikari pool → decrypt credential: `src/main/java/com/company/logicstic/service/TenantProvisioningService.java`, `src/main/java/com/company/logicstic/service/TenantMigrationService.java`, `src/main/java/com/company/logicstic/service/TenantCredentialCipher.java`. [Unverified] Chưa có bằng chứng về vận hành nhiều replica.
