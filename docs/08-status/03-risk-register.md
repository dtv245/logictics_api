# Đăng ký rủi ro

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Đăng ký rủi ro |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Xác suất/tác động là đánh giá sơ bộ to-be, cần owner duyệt.

| ID | Xác suất | Tác động | Rủi ro | Biện pháp | Bằng chứng |
|---|---|---|---|---|---|
| RISK-01 | Medium | High | Một tenant migration lỗi làm startup dừng; tenant khác có thể đã migrate | Preflight từng tenant, backup, forward fix | `src/main/java/com/company/logicstic/tenancy/TenantMigrationBootstrapConfiguration.java` |
| RISK-02 | Medium | High | Pool N tenant × max connections gây cạn DB | Giới hạn tổng connection/capacity test | `src/main/java/com/company/logicstic/tenancy/TenantDataSourceService.java` |
| RISK-06 | Low | High | Thanh toán trùng khi adapter mới bỏ idempotency | Concurrent contract tests | `src/main/java/com/company/logicstic/service/billing/PaymentService.java` |
| RISK-08 | Medium | High | V59 bỏ cột khi binary cũ hoặc object ngoài source còn dùng cột | Tắt mọi instance cũ, backup/dry-run từng tenant, xác minh guard mới trước khi mở dịch vụ | `src/main/resources/db/migration/tenant/V59__drop_legacy_payment_tenant_id.sql`; [ADR-005](../02-architecture/adr/ADR-005.md) |
| RISK-09 | Medium | Medium | Dữ liệu loại trừ cho công thức xếp hạng v2 chưa chứng minh đầy đủ (Q-14) | Công thức đã chốt; giữ v1 cho tới khi có trường `responsibility` và nguồn dữ liệu từng loại trừ | `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java`; [08-reports-and-metrics](../01-business/08-reports-and-metrics.md) |

Chi tiết bảo mật ở repo private: RISK-03 [private], RISK-04 [private], RISK-07 [private].
