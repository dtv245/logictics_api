# Cơ chế xuyên suốt

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Cơ chế xuyên suốt |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

| Chủ đề | As-is | Bằng chứng |
|---|---|---|
| Exception | Handler HTTP chung | `src/main/java/com/company/logicstic/exception/GlobalExceptionHandler.java` |
| Request ID | X-Request-Id filter | `src/main/java/com/company/logicstic/config/RequestIdFilter.java` |
| Audit | JPA auditing | `src/main/java/com/company/logicstic/config/JpaAuditingConfiguration.java` |
| CalculationSnapshot | Lưu kết quả tính | `src/main/java/com/company/logicstic/service/calculation/CalculationSnapshotService.java` |
| Optimistic lock | V37 thêm version | `src/main/resources/db/migration/tenant/V37__add_optimistic_locking_to_core_entities.sql` |
| Money | BigDecimal và scale theo currency | `src/main/java/com/company/logicstic/common/MoneyRoundingPolicy.java` |
| Validation | Bean validation/validator | `src/main/java/com/company/logicstic/service/load/LoadRequestValidator.java` |

NFR-01 [Implemented]: router yêu cầu tenant context (`src/main/java/com/company/logicstic/tenancy/TenantRoutingDataSource.java :: determineTargetDataSource`). NFR-02 [Partial]: request ID có filter; correlation xuyên job chưa chứng minh (`src/main/java/com/company/logicstic/config/RequestIdFilter.java`).
