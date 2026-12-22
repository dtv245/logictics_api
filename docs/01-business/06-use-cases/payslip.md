# Use cases PAYSLIP

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Use cases PAYSLIP |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Mỗi use case dưới đây ghi nhận một thao tác HTTP as-is. Actor cụ thể được tra từ [ma trận quyền](../07-permissions-matrix.md); tiền điều kiện chung là xác thực và tenant hợp lệ nếu route không public. Bằng chứng: `src/main/java/com/company/logicstic/config/SecurityConfig.java`, `src/main/java/com/company/logicstic/tenancy/TenantJwtClaimFilter.java`.

| UC | Actor | Tiền điều kiện | Luồng chính/hậu điều kiện | Ngoại lệ | Given/When/Then | BR | API | Test | Bằng chứng |
|---|---|---|---|---|---|---|---|---|---|
| UC-PAYSLIP-02 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/payslips/{id} → PayslipController.get; trả PayslipView | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/payslips/{id}; Then nhận PayslipView | — | API-PAYSLIP-02 | `src/test/java/com/company/logicstic/service/payroll/PayslipPdfRendererTest.java` | `src/main/java/com/company/logicstic/controller/payroll/PayslipController.java :: PayslipController.get` |
| UC-PAYSLIP-03 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/payslips/{id}/pdf → PayslipController.pdf; trả ResponseEntity<byte[]> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/payslips/{id}/pdf; Then nhận ResponseEntity<byte[]> | — | API-PAYSLIP-03 | `src/test/java/com/company/logicstic/service/payroll/PayslipPdfRendererTest.java` | `src/main/java/com/company/logicstic/controller/payroll/PayslipController.java :: PayslipController.pdf` |

Các mục self-service liên quan Q-17: [private]. Chi tiết ở repo private.
