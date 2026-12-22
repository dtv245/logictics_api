# Hợp đồng API TENANT

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API TENANT |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-TENANT-01 PUT /api/payroll/configuration/tenant-default | TenantDefault | PayrollJurisdiction | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayrollConfigurationController.java :: PayrollConfigurationController.tenant` |

## Request fields từ DTO

### TenantDefault

`src/main/java/com/company/logicstic/dto/payroll/PayrollConfigurationRequests.java :: TenantDefault`

```java
@NotNull PayrollJurisdiction jurisdiction
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
