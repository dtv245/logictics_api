# Hợp đồng API EMPLOYEE

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API EMPLOYEE |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-EMPLOYEE-01 GET /api/employees | — | ResponseEntity<ApiResponse<PagedResponse<EmployeeView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/employee/EmployeeController.java :: EmployeeController.search` |
| API-EMPLOYEE-02 POST /api/employees | CreateEmployeeRequest | ResponseEntity<ApiResponse<EmployeeView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/employee/EmployeeController.java :: EmployeeController.create` |
| API-EMPLOYEE-03 DELETE /api/employees/{id} | — | ResponseEntity<ApiResponse<Void>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/employee/EmployeeController.java :: EmployeeController.delete` |
| API-EMPLOYEE-04 GET /api/employees/{id} | — | ResponseEntity<ApiResponse<EmployeeView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/employee/EmployeeController.java :: EmployeeController.getById` |
| API-EMPLOYEE-05 PUT /api/employees/{id} | CreateEmployeeRequest | ResponseEntity<ApiResponse<EmployeeView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/employee/EmployeeController.java :: EmployeeController.update` |

## Request fields từ DTO

### CreateEmployeeRequest

`src/main/java/com/company/logicstic/dto/employee/CreateEmployeeRequest.java :: CreateEmployeeRequest`

```java
@NotBlank @Email String email,
@NotBlank String firstName,
@NotBlank String lastName,
String phoneNumber,
@NotBlank String salaryType,
@NotBlank String status,
@NotNull OffsetDateTime joinedDate,
UUID roleId,
@NotNull BigDecimal salaryAmount,
@NotBlank String salaryCurrency,
String addressLine1,
String addressLine2,
String addressCity,
String addressState,
String addressZipCode,
String addressCountry
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
