# Kiến trúc xác thực và phân quyền

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Kiến trúc xác thực và phân quyền |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

HTTP chain: LarkAuthenticationFilter → TenantJwtClaimFilter (khi bật tenancy) → route matcher/Method Security → service/repository. `src/main/java/com/company/logicstic/config/SecurityConfig.java :: securityFilterChain`, `src/main/java/com/company/logicstic/tenancy/TenantMigrationBootstrapConfiguration.java :: tenantFilterRegistration`. JWT HMAC issuer/expiry ở `src/main/java/com/company/logicstic/integration/lark/auth/InternalTokenService.java :: validateInternalToken`. Tenant isolation ở [03-multi-tenancy](../02-architecture/03-multi-tenancy.md). Thiết kế yêu cầu secret manager và kiểm chứng danh tính theo môi trường; chi tiết vận hành ở repo private.
