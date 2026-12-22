# Use cases TERMINAL

| Thuộc tính | Giá trị |
|---|---|
| Mục đích | Use cases TERMINAL |
| Độc giả | BA/PO, dev, QA, security reviewer, vận hành |
| Owner |  |
| Trạng thái | [Partial] |
| Kiểm tra theo commit | `cbf0568610e50efe99f09c3e2ecd774675c600a6` |
| Ngày | 2026-11-09 |

Mỗi use case dưới đây ghi nhận một thao tác HTTP as-is. Actor cụ thể được tra từ [ma trận quyền](../07-permissions-matrix.md); tiền điều kiện chung là xác thực và tenant hợp lệ nếu route không public. Bằng chứng: `src/main/java/com/company/logicstic/config/SecurityConfig.java`, `src/main/java/com/company/logicstic/tenancy/TenantJwtClaimFilter.java`.

| UC | Actor | Tiền điều kiện | Luồng chính/hậu điều kiện | Ngoại lệ | Given/When/Then | BR | API | Test | Bằng chứng |
|---|---|---|---|---|---|---|---|---|---|
| UC-TERMINAL-01 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/terminals → TerminalController.search; trả ResponseEntity<ApiResponse<PagedResponse<TerminalView>>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/terminals; Then nhận ResponseEntity<ApiResponse<PagedResponse<TerminalView>>> | — | API-TERMINAL-01 | `src/test/java/com/company/logicstic/service/load/TerminalServiceTest.java` | `src/main/java/com/company/logicstic/controller/load/TerminalController.java :: TerminalController.search` |
| UC-TERMINAL-02 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | POST /api/terminals → TerminalController.create; trả ResponseEntity<ApiResponse<TerminalView>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi POST /api/terminals; Then nhận ResponseEntity<ApiResponse<TerminalView>> | — | API-TERMINAL-02 | `src/test/java/com/company/logicstic/service/load/TerminalServiceTest.java` | `src/main/java/com/company/logicstic/controller/load/TerminalController.java :: TerminalController.create` |
| UC-TERMINAL-03 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | DELETE /api/terminals/{id} → TerminalController.delete; trả ResponseEntity<ApiResponse<Void>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi DELETE /api/terminals/{id}; Then nhận ResponseEntity<ApiResponse<Void>> | — | API-TERMINAL-03 | `src/test/java/com/company/logicstic/service/load/TerminalServiceTest.java` | `src/main/java/com/company/logicstic/controller/load/TerminalController.java :: TerminalController.delete` |
| UC-TERMINAL-04 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | GET /api/terminals/{id} → TerminalController.getById; trả ResponseEntity<ApiResponse<TerminalView>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When đọc GET /api/terminals/{id}; Then nhận ResponseEntity<ApiResponse<TerminalView>> | — | API-TERMINAL-04 | `src/test/java/com/company/logicstic/service/load/TerminalServiceTest.java` | `src/main/java/com/company/logicstic/controller/load/TerminalController.java :: TerminalController.getById` |
| UC-TERMINAL-05 [Implemented] | Theo SecurityConfig | Request hợp lệ; ID tồn tại nếu có | PUT /api/terminals/{id} → TerminalController.update; trả ResponseEntity<ApiResponse<TerminalView>> | Validation/auth/không tìm thấy theo handler | Given request hợp lệ; id tồn tại nếu có; When gửi PUT /api/terminals/{id}; Then nhận ResponseEntity<ApiResponse<TerminalView>> | — | API-TERMINAL-05 | `src/test/java/com/company/logicstic/service/load/TerminalServiceTest.java` | `src/main/java/com/company/logicstic/controller/load/TerminalController.java :: TerminalController.update` |
