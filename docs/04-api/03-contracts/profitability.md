# Hợp đồng API PROFITABILITY

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API PROFITABILITY |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-PROFITABILITY-01 GET /api/reports/profitability/by-lane | — | ResponseEntity<ApiResponse<java.util.List<com.company.logicstic.dto.profitability.LaneProfitabilityReport>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.profitabilityByLane` |
| API-PROFITABILITY-02 GET /api/reports/profitability/by-load | — | ResponseEntity<ApiResponse<java.util.List<com.company.logicstic.dto.profitability.LoadFinancialSummary>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.profitabilityByLoad` |
| API-PROFITABILITY-03 GET /api/reports/profitability/by-truck | — | ResponseEntity<ApiResponse<java.util.List<com.company.logicstic.dto.profitability.TruckProfitabilityReport>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.profitabilityByTruck` |

## Request fields từ DTO

[Unverified] Không trích được request DTO trong module này.

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
