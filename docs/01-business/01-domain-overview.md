# Bối cảnh, phạm vi và actor

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Bối cảnh, phạm vi và actor |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

[Implemented] Phạm vi suy từ entity/controller hiện có: customer, employee/role, driver profile, truck/inspection, load/trip, billing/payment, cost, settlement/payroll, Lark, AI/optimization. Bằng chứng: `src/main/java/com/company/logicstic/entity`, `src/main/java/com/company/logicstic/controller`, `src/main/java/com/company/logicstic/ai`.

Actor HTTP ở code: ADMIN, ACCOUNTANT, DISPATCHER, PAYROLL, PAYROLL_MANAGER, DRIVER; thêm authenticated/public. Bằng chứng: `src/main/java/com/company/logicstic/config/SecurityConfig.java :: securityFilterChain`. Mục tiêu kinh doanh gốc và phạm vi ngoài hệ thống: [Unverified]; xem [10-open-questions](10-open-questions.md). Driver self routes vẫn tồn tại trong source; trạng thái sử dụng nghiệp vụ cần BA xác nhận.
