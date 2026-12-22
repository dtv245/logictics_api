# Hợp đồng API EXPENSE

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API EXPENSE |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-EXPENSE-01 POST /api/expenses/{id}/approve | — | ResponseEntity<ApiResponse<ExpenseApprovalService.ApprovalResult>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/cost/ExpenseApprovalController.java :: ExpenseApprovalController.approve` |
| API-EXPENSE-02 POST /api/expenses/{id}/reject | RejectExpenseRequest | ResponseEntity<ApiResponse<ExpenseApprovalService.ApprovalResult>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/cost/ExpenseApprovalController.java :: ExpenseApprovalController.reject` |
| API-EXPENSE-03 GET /api/reports/expenses | — | ResponseEntity<ApiResponse<ExpenseSummaryReport>> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/report/ReportController.java :: ReportController.getExpensesReport` |

## Request fields từ DTO

### RejectExpenseRequest

`src/main/java/com/company/logicstic/dto/cost/RejectExpenseRequest.java :: RejectExpenseRequest`

```java
@NotBlank @Size(max = 500) String reason
```

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.
