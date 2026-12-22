# Đăng ký nợ kỹ thuật

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Đăng ký nợ kỹ thuật |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Planned] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Công sức S/M/L là ước lượng to-be để lập kế hoạch, không phải số đo thực thi.

| ID | Ưu tiên | Mô tả | Tác động | Công sức | Bằng chứng |
|---|---|---|---|---|---|
| DEBT-01 | High | Dùng double cho revenue/percentage trong driver ranking [Planned] | Sai lệch precision và khó giải thích điểm | M | `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java` |
| DEBT-02 | High | V58 và V59 đã có trong source; rollout mọi tenant còn [Unverified] | Một lần dừng dịch vụ cần GO/NO-GO và restore đã diễn tập | M | `src/main/resources/db/migration/tenant/V59__drop_legacy_payment_tenant_id.sql`; [ADR-005](../02-architecture/adr/ADR-005.md) |
| DEBT-05 | Medium | Trạng thái Load/Trip dùng String [Planned] | Khó kiểm soát transition toàn cục | L | `src/main/java/com/company/logicstic/service/load/LoadService.java` |
| DEBT-06 | Medium | Compose đã bắt buộc biến DB credential; `SPRING_FLYWAY_ENABLED` còn mặc định false [Partial] | Cần cấu hình rollout migration rõ ràng | S | `docker-compose.yml:6-9,43-53` |
| DEBT-07 | Medium | Không pin Docker digest [Planned] | Rebuild không tái lập | S | `Dockerfile` |
| DEBT-09 | Low | Entity và migration còn legacy tên/quan hệ [Planned] | Khó onboarding/schema review | L | `src/main/resources/db/migration/tenant/V1__baseline_business_schema.sql` |
| DEBT-10 | Medium | AI dispatch cost/pay/margin ratio dùng Double/double [Planned] | Mất precision ở dữ liệu tư vấn quyết định | M | `src/main/java/com/company/logicstic/ai/dispatch/evidence/DispatchEvidenceService.java` |
| DEBT-12 | Medium | V59 thay guard V38 trong source; schema drift tại tenant còn [Unverified] | Dry-run và xác minh function ở mọi tenant trước deploy | M | `src/main/resources/db/migration/tenant/V59__drop_legacy_payment_tenant_id.sql`; [ADR-005](../02-architecture/adr/ADR-005.md) |

Chi tiết bảo mật ở repo private: DEBT-03 [private], DEBT-04 [private], DEBT-08 [private], DEBT-11 [private].
