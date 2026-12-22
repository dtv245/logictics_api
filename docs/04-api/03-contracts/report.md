# Hợp đồng API REPORT

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API REPORT |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-REPORT-01 GET /api/customers/{customerId}/balance | — | ResponseEntity<ApiResponse<CustomerBalanceReport>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.getCustomerBalance` |
| API-REPORT-02 GET /api/loads/{loadId}/financial-summary | — | ResponseEntity<ApiResponse<LoadProfitabilityReport>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.getLoadProfitability` |
| API-REPORT-03 GET /api/reports/financials/monthly | — | ResponseEntity<ApiResponse<MonthlyFinancialSummary>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.getMonthlyFinancials` |
| API-REPORT-04 GET /api/reports/operations/delays | — | ResponseEntity<ApiResponse<DeliveryDelayReport>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.getDelayReport` |
| API-REPORT-05 GET /api/reports/operations/exceptions-summary | — | ResponseEntity<ApiResponse<ExceptionSummaryReport>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.getExceptionsSummary` |
| API-REPORT-06 GET /api/reports/operations/on-time-delivery | — | ResponseEntity<ApiResponse<OtdReport>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.getOtdReport` |
| API-REPORT-07 GET /api/reports/operations/transit-time | — | ResponseEntity<ApiResponse<TransitTimeReport>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.getTransitTimeReport` |
| API-REPORT-08 GET /api/reports/revenue | — | ResponseEntity<ApiResponse<LoadRevenueSummary>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.getLoadRevenue` |

## Request fields từ DTO

[Unverified] Không trích được request DTO trong module này.

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
