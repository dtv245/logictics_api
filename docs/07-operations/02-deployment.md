# Triển khai Docker và migration

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Triển khai Docker và migration |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Compose có postgres, redis, api; phụ thuộc startup theo depends_on, healthcheck chỉ cho postgres/redis và image API. `docker-compose.yml`, `Dockerfile :: HEALTHCHECK`. Image Java 21 JRE, USER 1001; build stage chạy package với -DskipTests. `Dockerfile`. Trước deploy: cung cấp secret, xác nhận DB URL, bật Flyway khi có kế hoạch migration, chạy CI isolated. Trong multi-tenant, bootstrap migrate active tenants và fail startup nếu batch lỗi. `src/main/java/com/company/logicstic/tenancy/TenantMigrationBootstrapConfiguration.java :: migrateActiveTenants`. [Unverified] Không có bằng chứng orchestration/rollback production.
