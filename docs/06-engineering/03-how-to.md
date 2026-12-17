# Cách thêm module/endpoint/tenant

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Cách thêm module/endpoint/tenant |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Planned] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

1. Thêm entity/repository/service/DTO/mapper và migration đúng lane; tham khảo [03-migrations](../03-data/03-migrations.md).
2. Thêm controller, matcher capability và test HTTP tenant/role; tham khảo [01-conventions](../04-api/01-conventions.md) và [04-secure-coding-rules](../05-security/04-secure-coding-rules.md).
3. Với tenant mới, qua provisioning/registry/migration/pool, không tự set ThreadLocal ngoài lifecycle có finally; `src/main/java/com/company/logicstic/service/TenantProvisioningService.java`, `src/main/java/com/company/logicstic/config/TenantJwtClaimFilter.java :: doFilterInternal`.
4. Cập nhật docs BR/UC/API/data/permission/config tương ứng rồi chạy checklist [06-definition-of-done](06-definition-of-done.md).
