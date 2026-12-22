# Use cases ROLE

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Use cases ROLE |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Mỗi use case dưới đây ghi nhận một thao tác HTTP as-is. Actor cụ thể được tra từ [ma trận quyền](../07-permissions-matrix.md); tiền điều kiện chung là xác thực và tenant hợp lệ nếu route không public. Bằng chứng: `src/main/java/com/company/logicstic/config/SecurityConfig.java`, `src/main/java/com/company/logicstic/tenancy/TenantJwtClaimFilter.java`.

| UC | Actor | Tiền điều kiện | Luồng chính/hậu điều kiện | Ngoại lệ | Given/When/Then | BR | API | Test | Bằng chứng |
|---|---|---|---|---|---|---|---|---|---|
| UC-ROLE-01 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/roles → RoleController.list; trả ResponseEntity<ApiResponse<PagedResponse<RoleView>>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/roles; Then nhận ResponseEntity<ApiResponse<PagedResponse<RoleView>>> | — | API-ROLE-01 | [Unverified] | `src/main/java/com/company/logicstic/controller/employee/RoleController.java :: RoleController.list` |
| UC-ROLE-02 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | POST /api/roles → RoleController.create; trả ResponseEntity<ApiResponse<RoleView>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi POST /api/roles; Then nhận ResponseEntity<ApiResponse<RoleView>> | — | API-ROLE-02 | [Unverified] | `src/main/java/com/company/logicstic/controller/employee/RoleController.java :: RoleController.create` |
| UC-ROLE-03 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | DELETE /api/roles/{id} → RoleController.delete; trả ResponseEntity<ApiResponse<Void>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi DELETE /api/roles/{id}; Then nhận ResponseEntity<ApiResponse<Void>> | — | API-ROLE-03 | [Unverified] | `src/main/java/com/company/logicstic/controller/employee/RoleController.java :: RoleController.delete` |
| UC-ROLE-04 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/roles/{id} → RoleController.getById; trả ResponseEntity<ApiResponse<RoleView>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/roles/{id}; Then nhận ResponseEntity<ApiResponse<RoleView>> | — | API-ROLE-04 | [Unverified] | `src/main/java/com/company/logicstic/controller/employee/RoleController.java :: RoleController.getById` |
| UC-ROLE-05 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | PUT /api/roles/{id} → RoleController.update; trả ResponseEntity<ApiResponse<RoleView>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi PUT /api/roles/{id}; Then nhận ResponseEntity<ApiResponse<RoleView>> | — | API-ROLE-05 | [Unverified] | `src/main/java/com/company/logicstic/controller/employee/RoleController.java :: RoleController.update` |
