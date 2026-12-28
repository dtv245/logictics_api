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
| API-PROFITABILITY-01 GET /api/reports/profitability/by-lane | Query `from`, `to` (ngày ISO, tùy chọn) | ResponseEntity<ApiResponse<java.util.List<com.company.logicstic.dto.profitability.LaneProfitabilityReport>>> | `to` trước `from`: 400 `INVALID_REPORT_PERIOD` | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.profitabilityByLane` |
| API-PROFITABILITY-02 GET /api/reports/profitability/by-load | — | ResponseEntity<ApiResponse<java.util.List<com.company.logicstic.dto.profitability.LoadFinancialSummary>>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.profitabilityByLoad` |
| API-PROFITABILITY-03 GET /api/reports/profitability/by-truck | Query `from`, `to` (ngày ISO, tùy chọn) | ResponseEntity<ApiResponse<java.util.List<com.company.logicstic.dto.profitability.TruckProfitabilityReport>>> | `to` trước `from`: 400 `INVALID_REPORT_PERIOD` | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.profitabilityByTruck` |

## Lọc theo kỳ

`by-lane` và `by-truck` nhận `from`, `to` tùy chọn. Kỳ tính theo ngày giao `Load.deliveredAt` quy về `app.timezone`, gồm cả hai đầu; bỏ trống một đầu thì đầu đó mở. Không truyền cả hai thì lấy mọi đơn, kể cả đơn chưa giao.

Khi có lọc, đơn chưa có `deliveredAt` không nằm trong báo cáo.

## Request fields từ DTO

[Unverified] Không trích được request DTO trong module này.

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
