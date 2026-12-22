# Use cases EXPENSE

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Use cases EXPENSE |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Mỗi use case dưới đây ghi nhận một thao tác HTTP as-is. Actor cụ thể được tra từ [ma trận quyền](../07-permissions-matrix.md); tiền điều kiện chung là xác thực và tenant hợp lệ nếu route không public. Bằng chứng: `src/main/java/com/company/logicstic/config/SecurityConfig.java`, `src/main/java/com/company/logicstic/tenancy/TenantJwtClaimFilter.java`.

| UC | Actor | Tiền điều kiện | Luồng chính/hậu điều kiện | Ngoại lệ | Given/When/Then | BR | API | Test | Bằng chứng |
|---|---|---|---|---|---|---|---|---|---|
| UC-EXPENSE-01 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | POST /api/expenses/{id}/approve → ExpenseApprovalController.approve; trả ResponseEntity<ApiResponse<ExpenseApprovalService.ApprovalResult>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi POST /api/expenses/{id}/approve; Then nhận ResponseEntity<ApiResponse<ExpenseApprovalService.ApprovalResult>> | BR-EXPENSE-01 | API-EXPENSE-01 | `src/test/java/com/company/logicstic/service/cost/ExpenseApprovalServiceTest.java` | `src/main/java/com/company/logicstic/controller/cost/ExpenseApprovalController.java :: ExpenseApprovalController.approve` |
| UC-EXPENSE-02 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | POST /api/expenses/{id}/reject → ExpenseApprovalController.reject; trả ResponseEntity<ApiResponse<ExpenseApprovalService.ApprovalResult>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi POST /api/expenses/{id}/reject; Then nhận ResponseEntity<ApiResponse<ExpenseApprovalService.ApprovalResult>> | BR-EXPENSE-01 | API-EXPENSE-02 | `src/test/java/com/company/logicstic/service/cost/ExpenseApprovalServiceTest.java` | `src/main/java/com/company/logicstic/controller/cost/ExpenseApprovalController.java :: ExpenseApprovalController.reject` |
| UC-EXPENSE-03 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/reports/expenses → ReportController.getExpensesReport; trả ResponseEntity<ApiResponse<ExpenseSummaryReport>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/reports/expenses; Then nhận ResponseEntity<ApiResponse<ExpenseSummaryReport>> | — | API-EXPENSE-03 | `src/test/java/com/company/logicstic/integration/OperationsDashboardReportPostgresTest.java` | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.getExpensesReport` |
