# Use cases EMPLOYEE

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Use cases EMPLOYEE |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Mỗi use case dưới đây ghi nhận một thao tác HTTP as-is. Actor cụ thể được tra từ [ma trận quyền](../07-permissions-matrix.md); tiền điều kiện chung là xác thực và tenant hợp lệ nếu route không public. Bằng chứng: `src/main/java/com/company/logicstic/config/SecurityConfig.java`, `src/main/java/com/company/logicstic/tenancy/TenantJwtClaimFilter.java`.

| UC | Actor | Tiền điều kiện | Luồng chính/hậu điều kiện | Ngoại lệ | Given/When/Then | BR | API | Test | Bằng chứng |
|---|---|---|---|---|---|---|---|---|---|
| UC-EMPLOYEE-01 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/employees → EmployeeController.search; trả ResponseEntity<ApiResponse<PagedResponse<EmployeeView>>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/employees; Then nhận ResponseEntity<ApiResponse<PagedResponse<EmployeeView>>> | — | API-EMPLOYEE-01 | `src/test/java/com/company/logicstic/integration/EmployeeTypeMigrationPostgresTest.java` | `src/main/java/com/company/logicstic/controller/employee/EmployeeController.java :: EmployeeController.search` |
| UC-EMPLOYEE-02 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | POST /api/employees → EmployeeController.create; trả ResponseEntity<ApiResponse<EmployeeView>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi POST /api/employees; Then nhận ResponseEntity<ApiResponse<EmployeeView>> | — | API-EMPLOYEE-02 | `src/test/java/com/company/logicstic/integration/EmployeeTypeMigrationPostgresTest.java` | `src/main/java/com/company/logicstic/controller/employee/EmployeeController.java :: EmployeeController.create` |
| UC-EMPLOYEE-03 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | DELETE /api/employees/{id} → EmployeeController.delete; trả ResponseEntity<ApiResponse<Void>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi DELETE /api/employees/{id}; Then nhận ResponseEntity<ApiResponse<Void>> | — | API-EMPLOYEE-03 | `src/test/java/com/company/logicstic/integration/EmployeeTypeMigrationPostgresTest.java` | `src/main/java/com/company/logicstic/controller/employee/EmployeeController.java :: EmployeeController.delete` |
| UC-EMPLOYEE-04 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/employees/{id} → EmployeeController.getById; trả ResponseEntity<ApiResponse<EmployeeView>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/employees/{id}; Then nhận ResponseEntity<ApiResponse<EmployeeView>> | — | API-EMPLOYEE-04 | `src/test/java/com/company/logicstic/integration/EmployeeTypeMigrationPostgresTest.java` | `src/main/java/com/company/logicstic/controller/employee/EmployeeController.java :: EmployeeController.getById` |
| UC-EMPLOYEE-05 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | PUT /api/employees/{id} → EmployeeController.update; trả ResponseEntity<ApiResponse<EmployeeView>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi PUT /api/employees/{id}; Then nhận ResponseEntity<ApiResponse<EmployeeView>> | BR-EMPLOYEE-01 | API-EMPLOYEE-05 | `src/test/java/com/company/logicstic/integration/EmployeeTypeMigrationPostgresTest.java` | `src/main/java/com/company/logicstic/controller/employee/EmployeeController.java :: EmployeeController.update` |
