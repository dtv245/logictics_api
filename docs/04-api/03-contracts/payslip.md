# Hợp đồng API PAYSLIP

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Hợp đồng API PAYSLIP |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Schema dưới đây ghi tên DTO và Java signature được kiểm tra từ controller; JSON phải theo serialization/validation annotation trong DTO. Success envelope và lỗi dùng [01-conventions](../01-conventions.md).

| API | Request | Response | Validation/lỗi cần đọc | Bằng chứng |
|---|---|---|---|---|
| API-PAYSLIP-02 GET /api/payslips/{id} | — | PayslipView | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayslipController.java :: PayslipController.get` |
| API-PAYSLIP-03 GET /api/payslips/{id}/pdf | — | ResponseEntity<byte[]> | Annotation DTO/GlobalExceptionHandler | `src/main/java/com/company/logicstic/controller/payroll/PayslipController.java :: PayslipController.pdf` |

## Request fields từ DTO

[Unverified] Không trích được request DTO trong module này.

## JSON shape

```json
{"success":true,"code":"OK","message":"Request completed successfully","data":{},"errors":[],"meta":{}}
```

Đây là shape minh họa của ApiResponse, không phải payload cụ thể của từng endpoint; field thực tế xem DTO nêu trên. `src/main/java/com/company/logicstic/dto/ApiResponse.java :: success`.

Các mục self-service liên quan Q-17: [private]. Chi tiết ở repo private.
