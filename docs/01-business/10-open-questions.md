# Câu hỏi nghiệp vụ chưa xác minh

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Câu hỏi nghiệp vụ chưa xác minh |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

| ID | Câu hỏi BA/PO/khách hàng | Trạng thái / quyết định | Bằng chứng phát sinh |
|---|---|---|---|
| Q-01 | Driver có đăng nhập/self-service không? | Đã chốt: không; triển khai [Partial – trái Q1]. Q-17 [private]. | [private] |
| Q-02 | Payment.tenantId gán UUID ngẫu nhiên mang ý nghĩa nghiệp vụ/audit gì khi DB đã route theo tenant? | **Đã giải quyết:** V58 và V59 đã có trong source cho một lần deploy có ngừng dịch vụ; Q-13 là gate triển khai. Xem [ADR-005](../02-architecture/adr/ADR-005.md). | `src/main/resources/db/migration/tenant/V58__allow_payments_without_legacy_tenant_id.sql`; `src/main/java/com/company/logicstic/service/billing/PaymentService.java :: create` |
| Q-03 | Công thức điểm driver nào được BA phê duyệt? | **Còn mở — chờ BA phê duyệt** cấu hình 60/25/15, cửa sổ 30 ngày, tối thiểu 5 stop và các loại trừ ở [báo cáo](08-reports-and-metrics.md). Chưa thay code. | `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java:193-209`; `src/main/java/com/company/logicstic/dto/report/DriverRankingWeights.java:10-14` |
| Q-04 | Trạng thái Load/Trip/Invoice chuẩn và ai được chuyển từng cạnh là gì? | Còn mở | `src/main/java/com/company/logicstic/service/load/LoadService.java :: update/assignTruck` |
| Q-05 | Vì sao InvoiceStatus.fromString trả DRAFT cho giá trị lạ? | Còn mở | `src/main/java/com/company/logicstic/common/enums/InvoiceStatus.java :: fromString` |
| Q-06 | Mức làm tròn tiền theo currency và boundary có áp dụng cho tất cả báo cáo không? | Còn mở | `src/main/java/com/company/logicstic/common/MoneyRoundingPolicy.java :: getScaleForCurrency` |
| Q-07 | Có cho phép tenant registry auto-initialize và Lark default tenant trong production không? | Còn mở | `src/main/resources/application.yml :: app.tenancy/app.lark` |
| Q-08 | Lý do ban đầu của database-per-tenant, JWT tenant claim, Flyway validate và snapshot là gì? | Còn mở | `src/main/java/com/company/logicstic/tenancy/TenantRoutingDataSource.java :: determineTargetDataSource` |
| Q-09 | Payroll tax framework có jurisdiction/policy pháp lý được phê duyệt nào? | Còn mở | `src/main/java/com/company/logicstic/service/payroll/tax/ConfiguredPayrollTaxCalculator.java :: calculate` |
| Q-10 | Hai controller Accessorial cùng khai báo POST tạo charge và PUT approve: route nào là hợp đồng chính thức? | **Đã giải quyết:** chỉ `AccessorialController` có `@RestController`; `AccessorialChargeController` là adapter `@Deprecated` không đăng ký. Test context đầy đủ và `nodb` đã chạy. | `src/main/java/com/company/logicstic/controller/cost/AccessorialController.java:28-35`; `src/main/java/com/company/logicstic/controller/AccessorialChargeController.java:13-21`; `src/test/java/com/company/logicstic/LogicsticApplicationTests.java :: accessorialRoutesHaveOneRegisteredOwner` |
| Q-11 | AI dispatch expectedMarginRatio và pay/cost scoring có yêu cầu độ chính xác thập phân nào? | Còn mở | `src/main/java/com/company/logicstic/ai/dispatch/dto/AiDispatchDtos.java :: expectedMarginRatio` |
| Q-12 | Khi thiếu dữ liệu một thành phần của điểm driver, bỏ điểm, chia lại trọng số hay hiển thị “Chưa đủ dữ liệu”? | [Unverified] Quyết định Q-03 chưa quy định cách xử lý; chờ BA phê duyệt cùng Q-03. | `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java:171-209`; [08-reports-and-metrics](08-reports-and-metrics.md) |
| Q-13 | Trước deploy có xác nhận mọi binary/job/query ngoài repo đã ngừng dùng `payments.tenant_id`, backup và dry-run trên mọi tenant chưa? | [Unverified] Chỉ có source và migration; điều kiện GO/NO-GO của một lần dừng dịch vụ phải xác nhận bằng bằng chứng triển khai. | `src/main/resources/db/migration/tenant/V1__baseline_business_schema.sql:1268-1295`; [ADR-005](../02-architecture/adr/ADR-005.md) |
| Q-14 | Với Q-03, stop nào xác nhận lấy/giao đúng giờ, cách quy thuộc exception cho driver/load, và ba loại trừ được ghi nhận bằng nguồn dữ liệu nào? | [Unverified] Source hiện có mốc giờ và `LoadException`, nhưng chưa chứng minh đủ dữ liệu/cờ/quan hệ cho chính sách mới; BA và data owner cần xác nhận trước khi triển khai. | `src/main/java/com/company/logicstic/entity/TripStop.java:49-70`; `src/main/java/com/company/logicstic/entity/LoadException.java:36-58`; `src/main/java/com/company/logicstic/service/calculation/DriverRankingService.java:119-183` |
| Q-15 | Test payslip theo quyết định Q1 cần xử lý thế nào? | [Partial – trái Q1]; chi tiết ở repo private. | [private] |
| Q-16 | OpenAPI runtime phải công bố schema identity tên/shape nào sau các thay đổi hiện có? | [Unverified] Regression disposable lỗi NPE khi test truy cập `CurrentUserResponse.properties`; chưa xác định đây là drift tài liệu hay lỗi schema. | `src/test/java/com/company/logicstic/integration/CurrentUserApiPostgresTest.java:113-121`; `src/main/java/com/company/logicstic/config/OpenApiConfig.java` |
| Q-17 | Phụ thuộc frontend của self-service được chuyển/gỡ đồng bộ thế nào? | [Partial – trái Q1]. Hướng A: gỡ client và backend cùng release. Hướng B: chuyển nghiệp vụ cần dữ liệu sang API office/service account rồi gỡ route. Trạng thái production [Unverified]. | [private] |
