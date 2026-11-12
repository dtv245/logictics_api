# Bản đồ module/package

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Bản đồ module/package |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

| Package cấp 1 | Số Java file | Bằng chứng ví dụ |
|---|---:|---|
| LogisticApplication.java | 1 | `src/main/java/com/company/logicstic/LogisticApplication.java` |
| ai | 23 | `src/main/java/com/company/logicstic/ai/dispatch/AiDispatchService.java` |
| common | 22 | `src/main/java/com/company/logicstic/common/MoneyRoundingPolicy.java` |
| config | 23 | `src/main/java/com/company/logicstic/config/SecurityConfig.java` |
| controller | 61 | `src/main/java/com/company/logicstic/controller/DriverOperationalStatusController.java` |
| dto | 150 | `src/main/java/com/company/logicstic/dto/PageInfo.java` |
| entity | 81 | `src/main/java/com/company/logicstic/entity/PayrollPolicyVersion.java` |
| exception | 12 | `src/main/java/com/company/logicstic/exception/ApiException.java` |
| integration | 37 | `src/main/java/com/company/logicstic/integration/hos/HosFeasibilityService.java` |
| mapper | 17 | `src/main/java/com/company/logicstic/mapper/DriverAccidentMapper.java` |
| repository | 72 | `src/main/java/com/company/logicstic/repository/AiRunRepository.java` |
| service | 169 | `src/main/java/com/company/logicstic/service/DriverProfileSummaryService.java` |
| validation | 5 | `src/main/java/com/company/logicstic/validation/DeliveryAfterPickupValidator.java` |

```mermaid
flowchart LR
 Controller --> Service
 Service --> Repository
 Repository --> Entity
 Service --> Integration
 Service --> Mapper
 Mapper --> DTO
```

Đây là sơ đồ phụ thuộc điển hình suy từ package và import, không phải Maven multi-module. `pom.xml :: project`.
