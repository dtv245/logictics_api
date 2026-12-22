# Bản đồ module/package

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Bản đồ module/package |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Implemented] |
| Kiểm tra theo commit | commit cập nhật trang này |
| Ngày | 2026-12-23 |

Code chia theo tầng. `controller`, `service` và `domain` có thêm một cấp nghiệp vụ; các tầng còn lại để phẳng hoặc giữ cấu trúc riêng.

| Package cấp 1 | Số file Java | Chứa gì | Ví dụ |
|---|---:|---|---|
| ai | 22 | Gợi ý điều phối và phân tích bằng AI | `src/main/java/com/company/logicstic/ai/dispatch/AiDispatchService.java` |
| common | 24 | Kiểu và hàm dùng chung, không biết nghiệp vụ | `src/main/java/com/company/logicstic/common/MoneyRoundingPolicy.java` |
| config | 12 | Cấu hình Spring, bảo mật, lọc request | `src/main/java/com/company/logicstic/config/SecurityConfig.java` |
| controller | 63 | Endpoint HTTP, chia theo nghiệp vụ | `src/main/java/com/company/logicstic/controller/driver/DriverOperationalStatusController.java` |
| domain | 30 | Record và enum nghiệp vụ, không phụ thuộc Spring | `src/main/java/com/company/logicstic/domain/rating/RatingContract.java` |
| dto | 173 | Dữ liệu vào và ra của API | `src/main/java/com/company/logicstic/dto/PageInfo.java` |
| entity | 77 | Bảng dữ liệu (JPA) | `src/main/java/com/company/logicstic/entity/PayrollPolicyVersion.java` |
| exception | 12 | Lỗi nghiệp vụ và cách trả lỗi | `src/main/java/com/company/logicstic/exception/ApiException.java` |
| integration | 46 | Gọi hệ thống ngoài: Lark, HOS, định tuyến, optimization | `src/main/java/com/company/logicstic/integration/hos/HosFeasibilityService.java` |
| mapper | 18 | Đổi entity sang DTO | `src/main/java/com/company/logicstic/mapper/DriverAccidentMapper.java` |
| repository | 77 | Truy vấn dữ liệu | `src/main/java/com/company/logicstic/repository/AiRunRepository.java` |
| service | 148 | Xử lý nghiệp vụ, chia theo nghiệp vụ | `src/main/java/com/company/logicstic/service/driver/DriverProfileSummaryService.java` |
| tenancy | 14 | Đa công ty: chọn DB theo công ty, danh bạ công ty, migration từng DB | `src/main/java/com/company/logicstic/tenancy/TenantRegistryService.java` |
| validation | 5 | Ràng buộc kiểm tra dữ liệu vào dùng annotation | `src/main/java/com/company/logicstic/validation/DeliveryAfterPickupValidator.java` |

Số file theo nghiệp vụ:

| Tầng | Nghiệp vụ |
|---|---|
| controller | billing 5, cost 3, customer 1, driver 15, employee 2, fleet 2, load 9, optimization 3, payroll 8, rating 4, report 1, system 6, trip 4 |
| service | billing 4, calculation 14, cost 5, customer 1, driver 18, employee 2, fleet 3, load 10, optimization 10, payroll 40, profitability 4, rating 21, report 5, routing 4, system 4, trip 3 |
| domain | billing 2, cost 1, fleet 1, optimization 4, payroll 4, rating 18 |

## Tầng nào được dùng tầng nào

| Tầng | Được dùng |
|---|---|
| `controller` | `service`, `domain`, `dto` |
| `service` | `repository`, `integration`, `mapper`, `domain`, `entity`, `dto`, `tenancy` |
| `repository` | `entity`, `domain`, DTO dạng view khi query trả thẳng view |
| `mapper`, `dto` | `entity`, `domain` |
| `domain` | `common`, `exception` |

```mermaid
flowchart LR
 Controller --> Service
 Service --> Repository
 Service --> Integration
 Service --> Mapper
 Service --> Domain
 Service --> Tenancy
 Repository --> Entity
 Repository --> Domain
 Mapper --> DTO
```

Đây là phân tầng trong một module Maven, không phải Maven multi-module. `pom.xml :: project`.
