# Runbook vận hành

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Runbook vận hành |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

## Onboard tenant

Chạy Flyway với `src/main/resources/db/migration/registry` trên database registry → tạo database cho tenant → thêm tenant vào `tenant_registry` với mật khẩu đã mã hóa → khởi động lại để migrate mọi tenant active → request JWT tenant → pool được tạo lười. `src/main/java/com/company/logicstic/tenancy/TenantCredentialCipher.java :: encrypt`, `src/main/java/com/company/logicstic/tenancy/TenantMigrationBootstrapConfiguration.java :: migrateActiveTenants`, `src/main/java/com/company/logicstic/tenancy/TenantDataSourceService.java :: ensureTenantDataSource`.

Chưa có lệnh hay endpoint tạo tenant, các bước trên làm tay. Ứng dụng chỉ tự tạo bảng `tenant_registry`; các bảng còn lại của registry, gồm `oauth_state_nonces` mà đăng nhập Lark cần, phải qua Flyway.

## Migration lỗi

Đọc report failedTenant/pendingTenants, giữ nguyên migration đã áp dụng, tạo forward fix sau khi xác minh DB; không sửa version đã chạy. `src/main/java/com/company/logicstic/tenancy/TenantMigrationBootstrapConfiguration.java :: migrateActiveTenants`.

## Q-02: kiểm chứng V59 trên từng tenant

Chạy trên bản sao trước deploy và trên **mọi** tenant sau migration. Mỗi truy vấn dưới đây phải trả 0 hàng; riêng truy vấn function phải xác nhận `guard_payment_command_state()` tồn tại nhưng không nhắc cột. Cần kiểm chứng cả object tự tạo ngoài Flyway [Unverified].

```sql
-- 1. Cột
SELECT table_schema, table_name, column_name FROM information_schema.columns
WHERE table_name = 'payments' AND column_name = 'tenant_id';

-- 2. Index
SELECT schemaname, tablename, indexname FROM pg_indexes
WHERE tablename = 'payments' AND indexdef ~* 'tenant_id';

-- 3. Constraint
SELECT conname FROM pg_constraint
WHERE conrelid = 'payments'::regclass AND pg_get_constraintdef(oid) ~* 'tenant_id';

-- 4. Function, bao gồm guard V38 đã được V59 thay thế
SELECT n.nspname, p.proname FROM pg_proc p JOIN pg_namespace n ON n.oid = p.pronamespace
WHERE pg_get_functiondef(p.oid) ~* 'tenant_id'
  AND pg_get_functiondef(p.oid) ~* 'payments|payment_command';

-- 5. View
SELECT schemaname, viewname FROM pg_views
WHERE definition ~* 'tenant_id' AND definition ~* 'payments';
```

GO khi đã backup và thử restore từng tenant, dry-run trên bản sao có dữ liệu, tắt **mọi** instance cũ, chạy V58→V59, `ddl-auto=validate` và regression không lỗi mới. Tuyệt đối không rolling deploy. Nếu lỗi: giữ dịch vụ tắt, restore backup từng tenant và khởi động lại binary cũ với schema tương ứng; không sửa Flyway history.

## Xoay secret

Quy trình chi tiết ở repo private.

## Sự cố

403 INVALID_TENANT_CONTEXT: kiểm tra claim/registry active; 503 TENANT_UNAVAILABLE: kiểm tra registry/pool/DB. `src/main/java/com/company/logicstic/tenancy/TenantJwtClaimFilter.java :: doFilterInternal`.
