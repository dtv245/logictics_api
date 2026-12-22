# Use cases PROFITABILITY

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Use cases PROFITABILITY |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Mỗi use case dưới đây ghi nhận một thao tác HTTP as-is. Actor cụ thể được tra từ [ma trận quyền](../07-permissions-matrix.md); tiền điều kiện chung là xác thực và tenant hợp lệ nếu route không public. Bằng chứng: `src/main/java/com/company/logicstic/config/SecurityConfig.java`, `src/main/java/com/company/logicstic/tenancy/TenantJwtClaimFilter.java`.

| UC | Actor | Tiền điều kiện | Luồng chính/hậu điều kiện | Ngoại lệ | Given/When/Then | BR | API | Test | Bằng chứng |
|---|---|---|---|---|---|---|---|---|---|
| UC-PROFITABILITY-01 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/reports/profitability/by-lane → ReportController.profitabilityByLane; trả ResponseEntity<ApiResponse<java.util.List<com.company.logicstic.dto.profitability.LaneProfitabilityReport>>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/reports/profitability/by-lane; Then nhận ResponseEntity<ApiResponse<java.util.List<com.company.logicstic.dto.profitability.LaneProfitabilityReport>>> | BR-PROFITABILITY-01 | API-PROFITABILITY-01 | `src/test/java/com/company/logicstic/integration/OperationsDashboardReportPostgresTest.java` | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.profitabilityByLane` |
| UC-PROFITABILITY-02 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/reports/profitability/by-load → ReportController.profitabilityByLoad; trả ResponseEntity<ApiResponse<java.util.List<com.company.logicstic.dto.profitability.LoadFinancialSummary>>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/reports/profitability/by-load; Then nhận ResponseEntity<ApiResponse<java.util.List<com.company.logicstic.dto.profitability.LoadFinancialSummary>>> | BR-PROFITABILITY-01 | API-PROFITABILITY-02 | `src/test/java/com/company/logicstic/integration/OperationsDashboardReportPostgresTest.java` | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.profitabilityByLoad` |
| UC-PROFITABILITY-03 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/reports/profitability/by-truck → ReportController.profitabilityByTruck; trả ResponseEntity<ApiResponse<java.util.List<com.company.logicstic.dto.profitability.TruckProfitabilityReport>>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/reports/profitability/by-truck; Then nhận ResponseEntity<ApiResponse<java.util.List<com.company.logicstic.dto.profitability.TruckProfitabilityReport>>> | BR-PROFITABILITY-01 | API-PROFITABILITY-03 | `src/test/java/com/company/logicstic/integration/OperationsDashboardReportPostgresTest.java` | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.profitabilityByTruck` |
