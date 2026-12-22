# Hợp đồng API CUSTOMER

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API CUSTOMER |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-CUSTOMER-01 GET /api/customers | — | ResponseEntity<ApiResponse<PagedResponse<CustomerView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/customer/CustomerController.java :: CustomerController.search` |
| API-CUSTOMER-02 POST /api/customers | CreateCustomerRequest | ResponseEntity<ApiResponse<CustomerView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/customer/CustomerController.java :: CustomerController.create` |
| API-CUSTOMER-03 DELETE /api/customers/{id} | — | ResponseEntity<ApiResponse<Void>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/customer/CustomerController.java :: CustomerController.delete` |
| API-CUSTOMER-04 GET /api/customers/{id} | — | ResponseEntity<ApiResponse<CustomerView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/customer/CustomerController.java :: CustomerController.getById` |
| API-CUSTOMER-05 PUT /api/customers/{id} | CreateCustomerRequest | ResponseEntity<ApiResponse<CustomerView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/customer/CustomerController.java :: CustomerController.update` |

## Request fields từ DTO

### CreateCustomerRequest

`src/main/java/com/company/logicstic/dto/customer/CreateCustomerRequest.java :: CreateCustomerRequest`

```java
@NotBlank String name,
@Email String email,
String phone,
@NotBlank String status,
String notes,
String taxId,
@NotNull Boolean isVatExempt,
String addressLine1,
String addressLine2,
String addressCity,
String addressState,
String addressZipCode,
String addressCountry,
@PositiveOrZero(message = "Payment terms days must not be negative") Integer paymentTermsDays,
@Pattern(regexp = "^[A-Z]{3}$", message = "Default currency must be a 3-letter ISO 4217 code")
String defaultCurrency
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
