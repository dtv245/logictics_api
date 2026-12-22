# Hợp đồng API TERMINAL

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API TERMINAL |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-TERMINAL-01 GET /api/terminals | — | ResponseEntity<ApiResponse<PagedResponse<TerminalView>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/load/TerminalController.java :: TerminalController.search` |
| API-TERMINAL-02 POST /api/terminals | CreateTerminalRequest | ResponseEntity<ApiResponse<TerminalView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/load/TerminalController.java :: TerminalController.create` |
| API-TERMINAL-03 DELETE /api/terminals/{id} | — | ResponseEntity<ApiResponse<Void>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/load/TerminalController.java :: TerminalController.delete` |
| API-TERMINAL-04 GET /api/terminals/{id} | — | ResponseEntity<ApiResponse<TerminalView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/load/TerminalController.java :: TerminalController.getById` |
| API-TERMINAL-05 PUT /api/terminals/{id} | CreateTerminalRequest | ResponseEntity<ApiResponse<TerminalView>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/load/TerminalController.java :: TerminalController.update` |

## Request fields từ DTO

### CreateTerminalRequest

`src/main/java/com/company/logicstic/dto/terminal/CreateTerminalRequest.java :: CreateTerminalRequest`

```java
@NotBlank(message = "Name is required")
@Size(max = 200, message = "Name must be at most 200 characters")
String name,
@NotBlank(message = "Code is required")
@Size(max = 5, message = "Code must be at most 5 characters")
String code,
@NotBlank(message = "Country code is required")
@Size(max = 2, message = "Country code must be at most 2 characters")
String countryCode,
@NotBlank(message = "Type is required")
String type,
@Size(max = 2000, message = "Notes must be at most 2000 characters")
String notes,
@NotBlank(message = "City is required")
String addressCity,
@NotBlank(message = "Country is required")
String addressCountry,
@NotBlank(message = "Address line 1 is required")
String addressLine1,
String addressLine2,
@NotBlank(message = "State is required")
String addressState,
@NotBlank(message = "ZIP code is required")
String addressZipCode,
@DecimalMin(value = "-90", message = "Latitude must be between -90 and 90")
@DecimalMax(value = "90", message = "Latitude must be between -90 and 90")
Double latitude,
@DecimalMin(value = "-180", message = "Longitude must be between -180 and 180")
@DecimalMax(value = "180", message = "Longitude must be between -180 and 180")
Double longitude,
LocalTime workingHoursOpen,
LocalTime workingHoursClose
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
